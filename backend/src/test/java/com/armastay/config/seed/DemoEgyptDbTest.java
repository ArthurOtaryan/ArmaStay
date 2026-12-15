package com.armastay.config.seed;

import com.armastay.db.MySqlDbTestBase;
import com.armastay.entity.PriceAdjustment;
import com.armastay.entity.PriceAdjustmentStatus;
import com.armastay.entity.Room;
import com.armastay.pricing.EventPriceReasons;
import com.armastay.pricing.NightlyPriceResolver;
import com.armastay.pricing.PriceSuggestionService;
import com.armastay.repository.PriceAdjustmentRepository;
import com.armastay.repository.RoomRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Egypt scene on MySQL: the gala raises prices only where the host agreed, and the guest can see why. */
@EnabledIfEnvironmentVariable(named = "IT_DB_URL", matches = ".+")
class DemoEgyptDbTest extends MySqlDbTestBase {

    @Autowired
    private ApplicationContext application;
    @Autowired
    private RoomRepository rooms;
    @Autowired
    private PriceAdjustmentRepository adjustments;
    @Autowired
    private EventPriceReasons reasons;
    @Autowired
    private NightlyPriceResolver nights;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private com.armastay.amenities.AmenityService amenities;

    private final LocalDate today = LocalDate.of(LocalDate.now().getYear(), 12, 1);
    private final LocalDate gala = today.withDayOfMonth(31);
    private AnnotationConfigApplicationContext dev;
    private DemoEgyptSeeder seeder;

    @BeforeEach
    void start() {
        if (userRepository.findByEmail(DevSeedPlan.HOST_EMAIL).isEmpty()) {
            com.armastay.entity.User host = guest("host");
            host.setEmail(DevSeedPlan.HOST_EMAIL);
            userRepository.save(host);
        }
        jdbc.update("UPDATE rooms SET moderation_status = 'APPROVED' WHERE is_demo = TRUE AND city IN ('Sharm El Sheikh', 'Hurghada')");
        dev = new AnnotationConfigApplicationContext();
        dev.setParent(application);
        dev.getEnvironment().addActiveProfile("dev");
        dev.getEnvironment().getPropertySources().addFirst(new MapPropertySource("demo", Map.of("egypt.demo.enabled", "true")));
        // 1 December, whatever the real date is: the gala must be within the 90 days prices are suggested for.
        dev.registerBean("decemberClock", Clock.class,
                () -> Clock.fixed(today.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault()),
                definition -> definition.setPrimary(true));
        dev.register(PriceSuggestionService.class, DemoEgyptSeeder.class);
        dev.refresh();
        seeder = dev.getBean(DemoEgyptSeeder.class);
    }

    @AfterEach
    void hide() {
        dev.close();
        jdbc.update("DELETE FROM price_adjustments WHERE room_id IN (SELECT id FROM rooms WHERE city IN ('Sharm El Sheikh', 'Hurghada'))");
        jdbc.update("UPDATE rooms SET moderation_status = 'REJECTED' WHERE city IN ('Sharm El Sheikh', 'Hurghada')");
        jdbc.update("DELETE FROM events WHERE title LIKE 'Demo: Egypt%'");
    }

    @Test
    void theGalaRaisesOnlyAcceptedNightsAndTheGuestSeesWhy() {
        seeder.run();
        List<Room> hotels = hotels();
        assertEquals(8, hotels.size());
        assertTrue(hotels.stream().allMatch(Room::isDemo));

        for (Room hotel : hotels) {
            List<PriceAdjustment> prices = adjustments.findByRoomIdOrderByStayDateAsc(hotel.getId());
            assertEquals(List.of(gala.minusDays(1), gala, gala.plusDays(1)),
                    prices.stream().map(PriceAdjustment::getStayDate).toList(), hotel.getHotelName());
            boolean undecided = DemoEgyptSeeder.HOST_DECIDES.equals(hotel.getHotelName());
            assertTrue(prices.stream().allMatch(price -> price.getStatus()
                    == (undecided ? PriceAdjustmentStatus.SUGGESTED : PriceAdjustmentStatus.ACCEPTED)), hotel.getHotelName());

            List<EventPriceReasons.Reason> why = reasons.forStay(hotel, gala.minusDays(2), gala.plusDays(3));
            if (undecided) {
                assertTrue(why.isEmpty(), "no higher price until the host accepts it");
                continue;
            }
            assertEquals(3, why.size());
            Map<LocalDate, NightlyPriceResolver.Night> paid = new java.util.HashMap<>();
            nights.nights(hotel.getId(), hotel.getRoomPrice(), gala.minusDays(2), gala.plusDays(3))
                    .forEach(night -> paid.put(night.date(), night));
            for (EventPriceReasons.Reason reason : why) {
                assertEquals(DemoEgyptSeeder.TITLE_PREFIX + "New Year Gala in " + hotel.getCity(), reason.eventTitle());
                assertTrue(reason.percent() >= 5 && reason.percent() <= 40, hotel.getHotelName() + " " + reason);
                assertEquals(0, paid.get(reason.date()).price().compareTo(reason.price()), "the shown price is the paid price");
            }
            assertFalse(paid.get(gala.minusDays(2)).adjusted());
            assertFalse(paid.get(gala.plusDays(2)).adjusted());
        }
    }

    @Test
    void aSecondStartKeepsTheHostsDecisionsAndTheResetBringsTheSceneBack() {
        seeder.run();
        Room hotel = hotels().stream().filter(room -> !DemoEgyptSeeder.HOST_DECIDES.equals(room.getHotelName())).findFirst().orElseThrow();
        jdbc.update("UPDATE price_adjustments SET status = 'REJECTED' WHERE room_id = ?", hotel.getId());
        jdbc.update("UPDATE events SET status = 'CANCELLED' WHERE title LIKE 'Demo: Egypt%'");
        assertEquals(3, reasonsBeforeCancellation(hotel));

        seeder.run();
        assertEquals(8, hotels().size());
        assertEquals(2, galas("CANCELLED"), "a restart does not bring back a cancelled gala");
        assertTrue(reasons.forStay(hotel, gala, gala.plusDays(1)).isEmpty(), "a rejected price stays rejected");

        jdbc.update("DELETE FROM price_adjustments WHERE room_id IN (SELECT id FROM rooms WHERE city IN ('Sharm El Sheikh', 'Hurghada'))");
        seeder.restore();
        assertEquals(8, hotels().size());
        assertEquals(2, galas("APPROVED"));
        assertEquals(1, reasons.forStay(hotel, gala, gala.plusDays(1)).size());
    }

    @Test
    void aListingWithARealHotelNameIsRenamedInPlace() {
        DemoEgyptSeeder.DemoHotel invented = DemoEgyptSeeder.hotels().get(2);
        seeder.run();
        Room room = hotels().stream().filter(one -> invented.name().equals(one.getHotelName())).findFirst().orElseThrow();
        // As the first version left it: a real name, its position, text and photos.
        jdbc.update("UPDATE rooms SET hotel_name = ?, latitude = 27.948289, room_description = ?, room_photo_url = 'https://old' "
                + "WHERE id = ?", invented.replaces(), "Отель «" + invented.replaces() + "»", room.getId());
        jdbc.update("UPDATE room_images SET url = 'https://old' WHERE room_id = ?", room.getId());
        jdbc.update("UPDATE hotels SET name = ? WHERE id = ?", invented.replaces(), room.getHotel().getId());
        List<Long> before = hotels().stream().map(Room::getId).toList();

        seeder.run();
        assertEquals(before, hotels().stream().map(Room::getId).toList(), "no second copy");
        Room renamed = rooms.findById(room.getId()).orElseThrow();
        assertEquals(invented.name(), renamed.getHotelName());
        assertEquals(invented.lat(), renamed.getLatitude());
        assertEquals(invented.photos().get(0).url(), renamed.getRoomPhotoUrl());
        assertFalse(renamed.getRoomDescription().contains(invented.replaces()));
        assertEquals(invented.photos().stream().map(DemoEgyptSeeder.Photo::url).sorted().toList(),
                jdbc.queryForList("SELECT url FROM room_images WHERE room_id = ? ORDER BY url", String.class, room.getId())
                        .stream().sorted().toList());
        for (DemoEgyptSeeder.DemoHotel hotel : DemoEgyptSeeder.hotels()) {
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM hotels WHERE name = ?", Integer.class, hotel.replaces()));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM rooms WHERE hotel_name = ?", Integer.class, hotel.replaces()));
        }
        assertEquals(3, adjustments.findByRoomIdOrderByStayDateAsc(room.getId()).size(), "its prices stay");
    }

    @Test
    void inventedAmenitiesGoButAHostsOwnChoiceStays() {
        seeder.run();
        Room generated = hotels().get(0);
        Room chosen = hotels().get(1);
        amenities.replace(generated.getId(), DemoAmenityPlan.amenitiesFor(generated.getId(), generated.getPropertyKind(),
                generated.getCity(), generated.getMaxChildren()));
        amenities.replace(chosen.getId(), Map.of("AIR_CONDITIONING", "ALL_ROOMS"));

        seeder.run();
        Map<Long, List<com.armastay.dto.AmenityDTO>> left = amenities.forRooms(List.of(generated.getId(), chosen.getId()));
        assertTrue(left.get(generated.getId()).isEmpty());
        assertEquals(List.of("AIR_CONDITIONING"), left.get(chosen.getId()).stream()
                .map(com.armastay.dto.AmenityDTO::getCode).toList());
        assertTrue(DemoEgyptSeeder.isDemoHotel(generated));
        amenities.replace(chosen.getId(), Map.of());
    }

    /** A price accepted for an event that was cancelled still applies, but no longer names the event. */
    private int reasonsBeforeCancellation(Room rejected) {
        Room other = hotels().stream().filter(room -> !room.getId().equals(rejected.getId())
                && !DemoEgyptSeeder.HOST_DECIDES.equals(room.getHotelName())).findFirst().orElseThrow();
        List<EventPriceReasons.Reason> why = reasons.forStay(other, gala.minusDays(1), gala.plusDays(2));
        assertTrue(why.stream().allMatch(reason -> reason.eventTitle() == null));
        return why.size();
    }

    private List<Room> hotels() {
        return rooms.findByDemoTrueOrderByIdAsc().stream().filter(room -> DemoEgyptSeeder.TOWNS.contains(room.getCity()))
                .filter(room -> room.getModerationStatus() == com.armastay.entity.RoomModerationStatus.APPROVED).toList();
    }

    private int galas(String status) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM events WHERE title LIKE 'Demo: Egypt%' AND status = ?", Integer.class, status);
    }
}
