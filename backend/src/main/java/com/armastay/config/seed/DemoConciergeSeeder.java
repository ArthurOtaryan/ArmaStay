package com.armastay.config.seed;

import com.armastay.entity.AudienceScope;
import com.armastay.entity.Event;
import com.armastay.entity.EventCategory;
import com.armastay.entity.EventStatus;
import com.armastay.entity.ListingClaim;
import com.armastay.entity.MentionStance;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Review;
import com.armastay.entity.ReviewAspectMention;
import com.armastay.entity.ReviewTaggingState;
import com.armastay.entity.Room;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.entity.RoomProtectionLog;
import com.armastay.entity.User;
import com.armastay.honesty.HonestyAspect;
import com.armastay.honesty.HonestyReportService;
import com.armastay.honesty.HonestyText;
import com.armastay.pricing.HouseStayRules;
import com.armastay.repository.EventRepository;
import com.armastay.repository.ListingClaimRepository;
import com.armastay.repository.ReviewAspectMentionRepository;
import com.armastay.repository.ReviewRepository;
import com.armastay.repository.ReviewTaggingStateRepository;
import com.armastay.repository.RoomProtectionLogRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * CON-5: everything the concierge scene needs (dev profile only), without the model. One concert in Yerevan on a day
 * with no other Yerevan event (so "a concert in Yerevan on that day" is exactly this one) and six flats near the hall:
 * three fit every condition; one is quiet by its description but guests disprove it (the key moment: it is left out
 * and the chat says why); one is quiet but far above the usual price; one is quiet and usual but unprotected.
 * Listings are created once; the event is created again, from today, when the previous one is over.
 */
@Component
@Profile("dev")
@Order(160)
public class DemoConciergeSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoConciergeSeeder.class);

    /** DemoEventSeeder must not count or delete this event (see there). */
    public static final String TITLE_PREFIX = "Demo: Concierge — ";
    static final String CITY = "Yerevan";
    /** First candidate day; the first later day without another Yerevan event is taken. */
    static final int FIRST_DAY = 12;
    private static final int LAST_DAY = 60;
    private static final String MODEL = "demo-seed";

    static final DemoEventSeeder.DemoEvent CONCERT = new DemoEventSeeder.DemoEvent(TITLE_PREFIX + "Symphonic Evening",
            EventCategory.CONCERT, FIRST_DAY, 1, CITY, "Aram Khachaturian Concert Hall", null, AudienceScope.NATIONAL, 3,
            "Demo data: the concert of the AI concierge scene.", EventStatus.APPROVED);

    record DemoReview(int rating, String text, MentionStance stance, String quote, int daysAgo) {
        static DemoReview quiet(String text, String quote, int daysAgo) {
            return new DemoReview(5, text, MentionStance.SUPPORTS, quote, daysAgo);
        }

        static DemoReview loud(String text, String quote, int daysAgo) {
            return new DemoReview(2, text, MentionStance.CONTRADICTS, quote, daysAgo);
        }
    }

    /** @param priceFactor price relative to the median of similar Yerevan houses, so the colour holds on any catalog */
    record DemoFlat(String name, double latitude, double longitude, double priceFactor, boolean protection,
                    String description, String quote, List<DemoReview> reviews) {
    }

    private static final List<DemoReview> QUIET_A = List.of(
            DemoReview.quiet("Очень тихо ночью, выспались после концерта.", "Очень тихо ночью", 14),
            DemoReview.quiet("So quiet at night, we heard nothing from the street.", "So quiet at night", 33),
            DemoReview.quiet("Գիշերը շատ հանգիստ էր, լավ քնեցինք։", "Գիշերը շատ հանգիստ էր", 51),
            DemoReview.quiet("Тихий двор, окна не выходят на улицу.", "Тихий двор", 76));
    private static final List<DemoReview> QUIET_B = List.of(
            DemoReview.quiet("The courtyard is really quiet, even on Saturday.", "The courtyard is really quiet", 9),
            DemoReview.quiet("Тишина, как и обещали.", "Тишина, как и обещали", 40),
            DemoReview.quiet("Հանգիստ բակ, ոչ մի աղմուկ։", "Հանգիստ բակ, ոչ մի աղմուկ", 62));
    private static final List<DemoReview> LOUD = List.of(
            DemoReview.loud("Ночью под окнами шумят машины, спать невозможно.", "шумят машины, спать невозможно", 8),
            DemoReview.loud("Loud music from the bar downstairs until 3 am.", "Loud music from the bar downstairs", 21),
            DemoReview.loud("Գիշերը շատ աղմկոտ էր, չկարողացանք քնել։", "Գիշերը շատ աղմկոտ էր", 37),
            DemoReview.quiet("Нам было тихо, но мы приезжали зимой.", "Нам было тихо", 120));

    static final List<DemoFlat> FLATS = List.of(
            new DemoFlat("Demo: Opera Courtyard Flat", 40.1871, 44.5172, 0.90, true,
                    "Quiet flat in a closed courtyard, five minutes from the Opera.", "Quiet flat", QUIET_A),
            new DemoFlat("Demo: Maple Yard Studio", 40.1832, 44.5121, 0.95, true,
                    "Тихая студия окнами во двор с клёнами.", "Тихая студия", QUIET_B),
            new DemoFlat("Demo: Գրադարանի փողոցի բնակարան", 40.1893, 44.5235, 1.0, true,
                    "Հանգիստ բնակարան կանաչ փողոցում։", "Հանգիստ բնակարան", QUIET_A),
            new DemoFlat("Demo: Silent Night Flat", 40.1858, 44.5149, 0.85, true,
                    "Самая тихая квартира в центре: ночью слышно только тишину.", "Самая тихая квартира в центре", LOUD),
            new DemoFlat("Demo: Premium Quiet Loft", 40.1866, 44.5160, 1.9, true,
                    "Quiet designer loft next to the concert hall.", "Quiet designer loft", QUIET_B),
            new DemoFlat("Demo: Quiet Garden Room", 40.1849, 44.5190, 0.92, false,
                    "Тихая комната с окнами в сад.", "Тихая комната", QUIET_B));

    private final EventRepository eventRepository;
    private final RoomRepository roomRepository;
    private final UserRepository userRepository;
    private final ReviewRepository reviewRepository;
    private final ListingClaimRepository claimRepository;
    private final ReviewAspectMentionRepository mentionRepository;
    private final ReviewTaggingStateRepository taggingStateRepository;
    private final RoomProtectionLogRepository protectionLogRepository;
    private final DemoEventSeeder eventSeeder;
    private final HonestyReportService reportService;
    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactions;
    private final Clock clock;
    private final boolean enabled;

    public DemoConciergeSeeder(EventRepository eventRepository, RoomRepository roomRepository, UserRepository userRepository,
                               ReviewRepository reviewRepository, ListingClaimRepository claimRepository,
                               ReviewAspectMentionRepository mentionRepository, ReviewTaggingStateRepository taggingStateRepository,
                               RoomProtectionLogRepository protectionLogRepository, DemoEventSeeder eventSeeder,
                               HonestyReportService reportService, JdbcTemplate jdbcTemplate,
                               PlatformTransactionManager transactionManager, Clock clock,
                               @Value("${concierge.demo.enabled:false}") boolean enabled) {
        this.eventRepository = eventRepository;
        this.roomRepository = roomRepository;
        this.userRepository = userRepository;
        this.reviewRepository = reviewRepository;
        this.claimRepository = claimRepository;
        this.mentionRepository = mentionRepository;
        this.taggingStateRepository = taggingStateRepository;
        this.protectionLogRepository = protectionLogRepository;
        this.eventSeeder = eventSeeder;
        this.reportService = reportService;
        this.jdbcTemplate = jdbcTemplate;
        this.transactions = new TransactionTemplate(transactionManager);
        this.clock = clock;
        this.enabled = enabled;
    }

    @Override
    public void run(String... args) {
        if (!enabled) {
            return;
        }
        try {
            seed();
        } catch (RuntimeException exception) {
            // Demo data must never stop the application from starting.
            log.warn("Concierge demo skipped: {}", exception.getMessage());
        }
    }

    void seed() {
        Optional<User> host = userRepository.findByEmail(DevSeedPlan.HOST_EMAIL);
        List<User> guests = new ArrayList<>();
        for (int i = 5; i <= 8; i++) {
            userRepository.findByEmail("seed.user%02d@armastay.local".formatted(i)).ifPresent(guests::add);
        }
        if (host.isEmpty() || guests.size() < 4) {
            log.info("Concierge demo skipped: the dev seed users are missing.");
            return;
        }
        List<Long> created = transactions.execute(status -> createFlats(host.get(), guests));
        if (created != null && !created.isEmpty()) {
            created.forEach(roomRepository::refreshRatingStats);
            // Stored claims and tags only, no model call.
            created.forEach(reportService::reaggregate);
        }
        Event concert = transactions.execute(status -> upcomingConcert());
        if (concert != null) {
            log.info("Concierge demo ready ({} new listings): concert \"{}\" in Yerevan on {}. Ask for a quiet flat nearby, "
                    + "fairly priced and protected.", created == null ? 0 : created.size(), concert.getTitle(), concert.getStartsOn());
        }
    }

    /** Prices follow today's market, as on creation: the flats themselves do not count. */
    List<DemoListingState> states() {
        java.util.Set<String> own = FLATS.stream().map(DemoFlat::name).collect(java.util.stream.Collectors.toSet());
        BigDecimal usual = usualPrice(roomRepository.findAll().stream()
                .filter(room -> !(room.isDemo() && own.contains(room.getHotelName()))).toList());
        return FLATS.stream().map(flat -> {
            List<DemoListingState.ReviewState> reviews = new ArrayList<>();
            for (int i = 0; i < flat.reviews().size(); i++) {
                DemoReview review = flat.reviews().get(i);
                reviews.add(new DemoListingState.ReviewState(DemoListingState.guest(5 + i), review.text(), review.daysAgo(),
                        (room, guest) -> addReview(room, guest, review)));
            }
            return new DemoListingState(toRoom(flat, usual, null, null), flat.protection(),
                    new DemoListingState.StoredClaim(flat.quote(), MODEL), false, Map.of(), reviews);
        }).toList();
    }

    private List<Long> createFlats(User host, List<User> guests) {
        List<Room> catalog = roomRepository.findAll();
        List<Long> created = new ArrayList<>();
        BigDecimal usual = null;
        for (DemoFlat flat : FLATS) {
            if (catalog.stream().anyMatch(room -> room.isDemo() && flat.name().equals(room.getHotelName()))) {
                continue;
            }
            if (usual == null) {
                usual = usualPrice(catalog);
            }
            Room room = roomRepository.saveAndFlush(toRoom(flat, usual, host, photo(catalog, created.size())));
            if (flat.protection()) {
                RoomProtectionLog entry = new RoomProtectionLog();
                entry.setRoomId(room.getId());
                entry.setEnabled(true);
                entry.setChangedBy(host.getId());
                entry.setChangedAt(LocalDateTime.now(clock));
                protectionLogRepository.save(entry);
            }
            ListingClaim claim = new ListingClaim();
            claim.setRoomId(room.getId());
            claim.setAspect(HonestyAspect.NOISE);
            claim.setClaimText(flat.quote());
            claim.setSourceQuote(flat.quote());
            claim.setDescriptionHash(HonestyText.sha256(flat.description()));
            claim.setModel(MODEL);
            claimRepository.save(claim);
            for (int i = 0; i < flat.reviews().size(); i++) {
                addReview(room, guests.get(i), flat.reviews().get(i));
            }
            created.add(room.getId());
        }
        return created;
    }

    /** What ReviewAspectTagger would store; the tag-once state keeps a provider from re-tagging the demo. */
    private void addReview(Room room, User guest, DemoReview spec) {
        Review review = new Review();
        review.setRating(spec.rating());
        review.setComment(spec.text());
        review.setUser(guest);
        review.setRoom(room);
        review = reviewRepository.saveAndFlush(review);
        jdbcTemplate.update("UPDATE reviews SET created_at = ? WHERE id = ?",
                Timestamp.valueOf(LocalDate.now(clock).minusDays(spec.daysAgo()).atTime(12, 0)), review.getId());
        String hash = HonestyText.sha256(spec.rating() + "|" + spec.text().trim());
        ReviewAspectMention mention = new ReviewAspectMention();
        mention.setReviewId(review.getId());
        mention.setRoomId(room.getId());
        mention.setAspect(HonestyAspect.NOISE);
        mention.setStance(spec.stance());
        mention.setQuote(spec.quote());
        mention.setReviewHash(hash);
        mention.setModel(MODEL);
        mentionRepository.save(mention);
        ReviewTaggingState state = new ReviewTaggingState();
        state.setReviewId(review.getId());
        state.setRoomId(room.getId());
        state.setReviewHash(hash);
        state.setMentionCount(1);
        state.setModel(MODEL);
        state.setTaggedAt(LocalDateTime.now(clock));
        taggingStateRepository.save(state);
    }

    /** The median price of what the traffic light will compare these one-room flats with. */
    private static BigDecimal usualPrice(List<Room> catalog) {
        List<BigDecimal> prices = catalog.stream()
                .filter(room -> room.getModerationStatus() == RoomModerationStatus.APPROVED)
                .filter(room -> room.getPropertyKind() == PropertyKind.HOUSE && CITY.equalsIgnoreCase(room.getCity()))
                .filter(room -> room.getApartmentRooms() <= 2 && room.getRoomPrice() != null)
                .map(Room::getRoomPrice).sorted().toList();
        return prices.isEmpty() ? BigDecimal.valueOf(50) : prices.get(prices.size() / 2);
    }

    static Room toRoom(DemoFlat flat, BigDecimal usual, User host, String photo) {
        Room room = new Room();
        room.setHotelName(flat.name());
        room.setCity(CITY);
        room.setAddress("Yerevan (demo)");
        room.setLatitude(flat.latitude());
        room.setLongitude(flat.longitude());
        room.setRoomType("Apartment");
        room.setPropertyKind(PropertyKind.HOUSE);
        room.setApartmentRooms(1);
        room.setRoomPrice(usual.multiply(BigDecimal.valueOf(flat.priceFactor())).setScale(0, RoundingMode.HALF_UP));
        room.setRoomDescription(flat.description());
        room.setMaxAdults(2);
        room.setMaxChildren(1);
        room.setMaxCapacity(3);
        room.setMinNights(1); // the night of the concert
        HouseStayRules.applyDefaults(room);
        room.setEventProtection(flat.protection());
        room.setModerationStatus(RoomModerationStatus.APPROVED);
        room.setPrimaryPhoto(photo, null);
        room.setOwner(host);
        room.setDemo(true);
        return room;
    }

    private static String photo(List<Room> catalog, int index) {
        List<String> photos = catalog.stream().filter(room -> !room.isDemo() && room.getPropertyKind() == PropertyKind.HOUSE)
                .map(Room::getRoomPhotoUrl).filter(url -> url != null && !url.isBlank()).distinct().toList();
        return photos.isEmpty() ? null : photos.get(index % photos.size());
    }

    /** The current demo concert, or a new one on the first free day; null when every day has an event. */
    private Event upcomingConcert() {
        LocalDate today = LocalDate.now(clock);
        List<Event> active = eventRepository.findActiveFrom(today);
        Optional<Event> current = active.stream()
                .filter(event -> event.isDemo() && event.getTitle().startsWith(TITLE_PREFIX) && event.getStartsOn().isAfter(today))
                .findFirst();
        if (current.isPresent()) {
            return current.get();
        }
        for (int day = FIRST_DAY; day <= LAST_DAY; day++) {
            LocalDate date = today.plusDays(day);
            boolean taken = active.stream().anyMatch(event -> CITY.equalsIgnoreCase(event.getCity())
                    && !event.getStartsOn().isAfter(date) && !event.getEndsOn().isBefore(date));
            if (!taken) {
                Event fresh = eventSeeder.toEvent(CONCERT, today.plusDays(day - FIRST_DAY));
                Event event = eventRepository.findByTitleNormalizedAndStartsOnAndCity(
                        fresh.getTitleNormalized(), fresh.getStartsOn(), fresh.getCity()).orElse(fresh);
                if (event.getStatus() == EventStatus.CANCELLED && event.getId() != null) {
                    continue; // guests may have been told it is cancelled: take the next day instead of reviving it
                }
                event.setStatus(EventStatus.APPROVED);
                return eventRepository.save(event);
            }
        }
        log.info("Concierge demo concert skipped: every day has a Yerevan event.");
        return null;
    }
}
