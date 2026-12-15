package com.armastay.config.seed;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.amenities.AmenityService;
import com.armastay.entity.*;
import com.armastay.events.EventExtractor;
import com.armastay.events.VenueCatalog;
import com.armastay.honesty.HonestyReportService;
import com.armastay.pricing.HouseStayRules;
import com.armastay.pricing.PriceSuggestionService;
import com.armastay.repository.EventRepository;
import com.armastay.repository.ListingHonestyReportRepository;
import com.armastay.repository.PriceAdjustmentRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.repository.UserRepository;
import com.armastay.service.implementations.HotelService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * "New Year gala in Egypt" (dev only): invented hotels with free-licensed photos of the resorts, an invented gala evening
 * of each resort town, and the event prices that follow from it. The percent is computed by the ordinary
 * {@link PriceSuggestionService} and accepted as the host would. {@link #HOST_DECIDES} stays undecided, so the demo can
 * show that nothing changes until the host agrees. The gala belongs to the town, never to a hotel, and names no artists.
 */
@Component
@Profile("dev")
@Order(148)
public class DemoEgyptSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoEgyptSeeder.class);

    public static final String TITLE_PREFIX = "Demo: Egypt — ";
    static final String HOST_DECIDES = "Samarine Cove Resort";
    static final List<String> TOWNS = List.of("Sharm El Sheikh", "Hurghada");

    record Photo(String url, String author, String license, String source) {
    }

    /** @param replaces the real hotel name the first version used: a listing that still has it is renamed */
    record DemoHotel(String name, String replaces, String city, double lat, double lon, int price, List<Photo> photos) {
    }

    private final RoomRepository roomRepository;
    private final UserRepository userRepository;
    private final EventRepository eventRepository;
    private final PriceAdjustmentRepository adjustmentRepository;
    private final PriceSuggestionService priceSuggestions;
    private final HotelService hotelService;
    private final VenueCatalog venueCatalog;
    private final AmenityService amenityService;
    private final ListingHonestyReportRepository reportRepository;
    private final HonestyReportService reportService;
    private final Clock clock;
    private final TransactionTemplate transactions;
    private final boolean enabled;

    public DemoEgyptSeeder(RoomRepository roomRepository, UserRepository userRepository, EventRepository eventRepository,
                           PriceAdjustmentRepository adjustmentRepository, PriceSuggestionService priceSuggestions,
                           HotelService hotelService, VenueCatalog venueCatalog, AmenityService amenityService,
                           ListingHonestyReportRepository reportRepository, HonestyReportService reportService, Clock clock,
                           PlatformTransactionManager transactionManager,
                           @Value("${egypt.demo.enabled:false}") boolean enabled) {
        this.roomRepository = roomRepository;
        this.userRepository = userRepository;
        this.eventRepository = eventRepository;
        this.adjustmentRepository = adjustmentRepository;
        this.priceSuggestions = priceSuggestions;
        this.hotelService = hotelService;
        this.venueCatalog = venueCatalog;
        this.amenityService = amenityService;
        this.reportRepository = reportRepository;
        this.reportService = reportService;
        this.clock = clock;
        this.transactions = new TransactionTemplate(transactionManager);
        this.enabled = enabled;
    }

    static List<DemoHotel> hotels() {
        try (InputStream in = new ClassPathResource("seed/egypt.json").getInputStream()) {
            return new ObjectMapper().readValue(in, new TypeReference<>() {
            });
        } catch (IOException e) {
            throw new IllegalStateException("seed/egypt.json cannot be read", e);
        }
    }

    @Override
    public void run(String... args) {
        seed(false);
    }

    /** For the demo reset, which removes the gala and the host's prices: a retired gala is approved again. */
    void restore() {
        seed(true);
    }

    private void seed(boolean approveAgain) {
        if (!enabled) {
            return;
        }
        Optional<User> host = userRepository.findByEmail(DevSeedPlan.HOST_EMAIL);
        if (host.isEmpty()) {
            log.info("Egypt demo skipped: seed host {} is missing (the dev seed did not run).", DevSeedPlan.HOST_EMAIL);
            return;
        }
        List<DemoHotel> hotels = hotels();
        List<Room> rooms = transactions.execute(status -> {
            TOWNS.forEach(town -> gala(town, approveAgain));
            List<Room> demo = roomRepository.findByDemoTrueOrderByIdAsc();
            return hotels.stream().map(hotel -> find(demo, hotel.name(), hotel.city())
                    .or(() -> find(demo, hotel.replaces(), hotel.city()).map(room -> rename(room, hotel)))
                    .orElseGet(() -> roomRepository.save(toRoom(hotel, host.get())))).toList();
        });
        rooms.forEach(this::removeInventedAmenities);
        LocalDate today = LocalDate.now(clock);
        // A listing whose prices were already offered is left as the host decided.
        List<Room> fresh = rooms.stream().filter(room -> adjustmentRepository
                .findByRoomIdAndStayDateGreaterThanEqualOrderByStayDateAsc(room.getId(), today).isEmpty()).toList();
        if (fresh.isEmpty()) {
            return;
        }
        priceSuggestions.runFor(fresh.stream().map(Room::getId).toList());
        fresh.stream().filter(room -> !HOST_DECIDES.equals(room.getHotelName()))
                .forEach(room -> priceSuggestions.acceptAll(host.get(), room.getId()));
        log.info("Egypt demo ready: {} hotels, gala on {} (prices appear {} days before it). \"{}\" waits for the host.",
                rooms.size(), galaDate(today), PriceSuggestionService.HORIZON_DAYS, HOST_DECIDES);
    }

    private static Optional<Room> find(List<Room> rooms, String name, String city) {
        return rooms.stream().filter(room -> name.equals(room.getHotelName()) && city.equals(room.getCity())).findFirst();
    }

    /** Same listing (its prices, bookings and reviews stay), but nothing in it names a real hotel any more. */
    private Room rename(Room room, DemoHotel hotel) {
        Hotel old = room.getHotel();
        describe(room, hotel);
        room.getImages().removeIf(image -> !image.isPrimary());
        addPhotos(room, hotel);
        if (old != null && roomRepository.countByHotelId(old.getId()) == 1) {
            old.setName(hotel.name());
            old.setLatitude(hotel.lat());
            old.setLongitude(hotel.lon());
        } else {
            hotelService.attachToRoom(room, null, hotel.name());
        }
        return roomRepository.save(room);
    }

    static boolean isDemoHotel(Room room) {
        return room.isDemo() && room.getCity() != null && TOWNS.contains(room.getCity());
    }

    /** An earlier start ticked generated amenities. Only exactly that set is removed, never what a host chose. */
    private void removeInventedAmenities(Room room) {
        Map<String, String> current = new HashMap<>();
        amenityService.forRooms(List.of(room.getId())).getOrDefault(room.getId(), List.of())
                .forEach(amenity -> current.put(amenity.getCode(), amenity.getDetail()));
        if (current.isEmpty() || !current.equals(new HashMap<>(DemoAmenityPlan.amenitiesFor(
                room.getId(), room.getPropertyKind(), room.getCity(), room.getMaxChildren())))) {
            return;
        }
        amenityService.replace(room.getId(), Map.of());
        if (room.getModerationStatus() == RoomModerationStatus.APPROVED) {
            amenityService.snapshotApproved(room.getId());
            if (reportRepository.existsById(room.getId())) {
                reportService.reaggregate(room.getId());
            }
        }
    }

    /** 31 December: the evening lasts past midnight, so it ends on 1 January. */
    static LocalDate galaDate(LocalDate today) {
        return today.getDayOfYear() == 1 ? LocalDate.of(today.getYear() - 1, 12, 31) : LocalDate.of(today.getYear(), 12, 31);
    }

    private void gala(String town, boolean approveAgain) {
        LocalDate day = galaDate(LocalDate.now(clock));
        String title = TITLE_PREFIX + "New Year Gala in " + town;
        Optional<Event> existing = eventRepository.findByTitleNormalizedAndStartsOnAndCity(
                EventExtractor.normalizeTitle(title), day, town);
        if (existing.isPresent()) {
            if (approveAgain) {
                existing.get().setStatus(EventStatus.APPROVED);
                eventRepository.save(existing.get());
            }
            return;
        }
        Event event = new Event();
        event.setTitle(title);
        event.setTitleNormalized(EventExtractor.normalizeTitle(title));
        event.setCategory(EventCategory.CONCERT);
        event.setStartsOn(day);
        event.setEndsOn(day.plusDays(1));
        event.setCity(town);
        venueCatalog.locate(null, town).ifPresent(location -> {
            event.setVenueName(location.venueName());
            event.setLatitude(location.latitude());
            event.setLongitude(location.longitude());
            event.setVenueApproximate(location.approximate());
        });
        event.setAudienceScope(AudienceScope.INTERNATIONAL);
        event.setPopularity(5);
        event.setPopularityReason("Demo data: an invented New Year gala evening of the resort; guests fly in from abroad.");
        event.setSourceName("demo data");
        event.setStatus(EventStatus.APPROVED);
        event.setDemo(true);
        eventRepository.save(event);
    }

    private Room toRoom(DemoHotel hotel, User host) {
        Room room = new Room();
        describe(room, hotel);
        room.setRoomType("Standard");
        room.setPropertyKind(PropertyKind.HOTEL);
        room.setApartmentRooms(1);
        room.setRoomPrice(BigDecimal.valueOf(hotel.price()));
        room.setMaxAdults(2);
        room.setMaxChildren(1);
        room.setMaxCapacity(3);
        HouseStayRules.applyDefaults(room);
        room.setModerationStatus(RoomModerationStatus.APPROVED);
        addPhotos(room, hotel);
        room.setOwner(host);
        room.setDemo(true);
        hotelService.attachToRoom(room, null, hotel.name());
        return room;
    }

    private static void describe(Room room, DemoHotel hotel) {
        room.setHotelName(hotel.name());
        room.setCity(hotel.city());
        room.setAddress(hotel.city() + ", Egypt");
        room.setLatitude(hotel.lat());
        room.setLongitude(hotel.lon());
        room.setRoomDescription("Номер «Стандарт» в отеле «" + hotel.name() + "», Египет. Демо-данные: отель, его название, место "
                + "на карте, цена и хозяин вымышленные. Фото курорта — из Wikimedia Commons, они показывают другие места.");
    }

    private static void addPhotos(Room room, DemoHotel hotel) {
        room.setPrimaryPhoto(hotel.photos().get(0).url(), null);
        for (int order = 1; order < hotel.photos().size(); order++) {
            RoomImage image = new RoomImage();
            image.setUrl(hotel.photos().get(order).url());
            image.setDisplayOrder(order);
            image.setPrimary(false);
            room.addImage(image);
        }
    }
}
