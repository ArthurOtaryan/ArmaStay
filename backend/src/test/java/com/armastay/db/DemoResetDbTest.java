package com.armastay.db;

import com.armastay.config.seed.DemoAmenitySeeder;
import com.armastay.config.seed.DemoConciergeSeeder;
import com.armastay.config.seed.DemoEventSeeder;
import com.armastay.config.seed.DemoFavoritesSeeder;
import com.armastay.config.seed.DemoHonestySeeder;
import com.armastay.config.seed.DemoProtectionSeeder;
import com.armastay.config.seed.DemoResetService;
import com.armastay.config.seed.DemoRouteSeeder;
import com.armastay.config.seed.DemoTripSeeder;
import com.armastay.config.seed.DevSeedPlan;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;
import com.armastay.entity.User;
import com.armastay.honesty.HonestyBackfill;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/**
 * PRD-5 on MySQL: rows that belong to other people are compared column by column before and after the reset, also
 * where they point at demo data; and a rehearsed demo comes back.
 */
@EnabledIfEnvironmentVariable(named = "IT_DB_URL", matches = ".+")
@TestPropertySource(properties = "honesty.host-grace-days=0")
class DemoResetDbTest extends MySqlDbTestBase {

    @Autowired
    private ApplicationContext application;
    @Autowired
    private JdbcTemplate jdbc;
    /** No model in tests; a busy backfill also shows that the reset reports it. */
    @MockBean
    private HonestyBackfill backfill;

    private AnnotationConfigApplicationContext dev;
    private DemoResetService service;

    @BeforeEach
    void devBeans() {
        // Other classes share the database: their Yerevan listings would decide the concierge prices.
        jdbc.update("UPDATE rooms SET moderation_status = 'REJECTED' WHERE moderation_status = 'APPROVED'");
        for (int price : new int[]{48, 49, 50, 50, 51, 52, 53}) {
            listing("Yerevan", PropertyKind.HOUSE, "Apartment", String.valueOf(price), 40.21, 44.49);
        }
        for (DevSeedPlan.UserSpec spec : DevSeedPlan.users()) {
            if (userRepository.findByEmail(spec.email()).isEmpty()) {
                User user = guest("seed");
                user.setEmail(spec.email());
                user.setRole(spec.role());
                userRepository.save(user);
            }
        }
        service = context("sk_test_reset").getBean(DemoResetService.class);
    }

    @AfterEach
    void hide() {
        dev.close();
        // Other people's rows of this class would keep their events in the next test.
        jdbc.update("DELETE FROM bookings WHERE booking_confirmation_code REGEXP '^(REAL|REHEARSAL|PAIDLIVE|SEED-DB)'");
        jdbc.update("DELETE FROM price_adjustments WHERE base_price = 77");
        jdbc.update("DELETE FROM favorites WHERE user_id IN (SELECT id FROM users WHERE email LIKE 'seed.%')");
        jdbc.update("UPDATE bookings SET status = 'CANCELLED' WHERE room_id IN (SELECT id FROM rooms WHERE is_demo = TRUE)");
        jdbc.update("UPDATE rooms SET moderation_status = 'REJECTED' WHERE moderation_status = 'APPROVED'");
        jdbc.update("UPDATE events SET status = 'REJECTED' WHERE is_demo = TRUE");
    }

    /** The dev-only beans in a child context of the test application, so no runner starts by itself. */
    private AnnotationConfigApplicationContext context(String stripeKey) {
        if (dev != null) {
            dev.close();
        }
        dev = new AnnotationConfigApplicationContext();
        dev.setParent(application);
        dev.getEnvironment().addActiveProfile("dev");
        dev.getEnvironment().getPropertySources().addFirst(new MapPropertySource("demo", Map.of(
                "demo.reset.enabled", "true", "routes.demo.enabled", "true", "trips.demo.enabled", "true",
                "concierge.demo.enabled", "true", "favorites.demo.enabled", "true", "stripe.secret.key", stripeKey)));
        dev.register(DemoEventSeeder.class, DemoHonestySeeder.class, DemoProtectionSeeder.class, DemoRouteSeeder.class,
                DemoTripSeeder.class, DemoAmenitySeeder.class, DemoConciergeSeeder.class, DemoFavoritesSeeder.class,
                DemoResetService.class);
        dev.refresh();
        return dev;
    }

    @Test
    void nothingOfOtherPeopleChangesEvenWhereItPointsAtDemoData() {
        reset();
        long flat = room("Demo: Opera Courtyard Flat");
        long silent = room("Demo: Silent Night Flat");
        long rock = event("Demo: Armenian Rock Arena Show");
        long jazz = event("Demo: Yerevan Winter Jazz Night");
        long cup = event("Demo: Republican Stadium Cup Final");
        long festival = event("Demo: Protection — Gyumri Wine Days");

        User guest = guest("real-guest");
        User host = guest("real-host");
        Room own = listing("Yerevan", PropertyKind.HOUSE, "Apartment", "77", 40.18, 44.51);
        own.setOwner(host);
        own = roomRepository.save(own);
        // Values no recalculation would give: they show that nobody recalculated them.
        jdbc.update("UPDATE rooms SET avg_rating = 3.3, review_count = 9 WHERE id = ?", own.getId());
        // An is_demo listing of somebody else is not demo data either.
        Room foreignDemo = listing("Yerevan", PropertyKind.HOUSE, "Apartment", "66", 40.18, 44.51);
        foreignDemo.setOwner(host);
        foreignDemo.setDemo(true);
        foreignDemo.setHotelName("Demo: Maple Yard Studio");
        foreignDemo.setRoomDescription("not yours");
        foreignDemo = roomRepository.save(foreignDemo);
        // No amenities: the start-up amenity seeder would fill them in.
        Room bare = listing("Yerevan", PropertyKind.HOUSE, "Apartment", "55", 40.18, 44.51);
        // Looks like a seed account, but it is not one.
        User lookalike = guest("lookalike");
        lookalike.setEmail("seed.user99@armastay.local");
        lookalike = userRepository.save(lookalike);

        LocalDate far = LocalDate.now().plusDays(80);
        long onDemo = booking(guest.getId(), flat, far, null, jazz, "REAL000001", "pi_real_1");
        long onOwn = booking(guest.getId(), own.getId(), far, null, rock, "REAL000002", null);
        long lookalikeBooking = booking(lookalike.getId(), own.getId(), far.plusDays(9), null, null, "REAL000003", null);
        long protectedStay = booking(guest.getId(), own.getId(), far.plusDays(5), null, festival, "REAL000004", null);
        jdbc.update("UPDATE events SET status = 'CANCELLED', status_reason = 'told the guest' WHERE id = ?", festival);
        jdbc.update("INSERT INTO event_protection_cases (booking_id, event_id, kind, offered_options, decide_by) "
                + "VALUES (?, ?, 'CANCELLED', '[\"REFUND\",\"KEEP\"]', ?)", protectedStay, festival, far);
        jdbc.update("INSERT INTO itineraries (guest_id, status, adults, payment_intent_id) VALUES (?, 'CONFIRMED', 2, ?)",
                guest.getId(), "pi_route_" + guest.getId());
        long route = jdbc.queryForObject("SELECT MAX(id) FROM itineraries WHERE guest_id = ?", Long.class, guest.getId());
        jdbc.update("INSERT INTO itinerary_legs (itinerary_id, seq, place, room_id, check_in, check_out, price_total, booking_id) "
                + "VALUES (?, 1, 'Yerevan', ?, ?, ?, 90, ?)", route, flat, far, far.plusDays(2), onDemo);
        jdbc.update("INSERT INTO favorites (user_id, room_id, created_at, saved_aspects) VALUES (?, ?, NOW(), '{}')", guest.getId(), silent);
        jdbc.update("INSERT INTO reviews (rating, comment, created_at, user_id, room_id) VALUES (4, 'a real guest', NOW(), ?, ?)",
                guest.getId(), silent);
        long review = jdbc.queryForObject("SELECT MAX(id) FROM reviews WHERE user_id = ?", Long.class, guest.getId());
        jdbc.update("INSERT INTO host_threads (guest_id, host_id, room_id, created_at, last_message_at) VALUES (?, ?, ?, NOW(), NOW())", guest.getId(),
                userRepository.findByEmail(DevSeedPlan.HOST_EMAIL).orElseThrow().getId(), flat);
        jdbc.update("INSERT INTO stay_blocks (room_id, start_date, end_date, reason, created_at) VALUES (?, ?, ?, 'OTHER', NOW())", own.getId(), far.plusDays(20), far.plusDays(22));
        jdbc.update("INSERT INTO room_amenities (room_id, code) VALUES (?, 'WIFI')", own.getId());
        price(own.getId(), far, "SUGGESTED", cup);
        price(own.getId(), far.plusDays(1), "ACCEPTED", rock);

        Map<String, String> before = others(guest, host, lookalike, List.of(own.getId(), foreignDemo.getId()), List.of(rock, jazz, festival));
        assertEquals(1, count("SELECT COUNT(*) FROM host_threads WHERE guest_id = " + guest.getId()));

        DemoResetService.Result result = reset();
        reset();

        Map<String, String> after = others(guest, host, lookalike, List.of(own.getId(), foreignDemo.getId()), List.of(rock, jazz, festival));
        before.forEach((what, rows) -> assertEquals(rows, after.get(what), what));
        assertEquals(0, count("SELECT COUNT(*) FROM room_amenities WHERE room_id IN (" + foreignDemo.getId() + "," + bare.getId() + ")"), "no amenities were added");
        assertEquals(flat, room("Demo: Opera Courtyard Flat"), "demo listings keep their ids");
        assertTrue(count("SELECT COUNT(*) FROM bookings WHERE id IN (" + onDemo + "," + onOwn + "," + lookalikeBooking + ")") == 3);
        assertEquals(1, count("SELECT COUNT(*) FROM reviews WHERE id = " + review));
        // The event with only an open suggestion keeps that row's link; what could not be reset is said.
        assertEquals(1, count("SELECT COUNT(*) FROM events WHERE id = " + cup));
        Set<String> warnings = result.warnings().stream().map(DemoResetService.Warning::code).collect(Collectors.toSet());
        assertTrue(warnings.containsAll(Set.of("EVENT_KEPT", "BOOKINGS_KEPT")), result.toString());
        assertFalse(scene(result, "protection").ready(), "its cancelled event belongs to another guest's case now");
    }

    @Test
    void aRehearsedDemoComesBackWithDatesFromToday() {
        DemoResetService.Result first = reset();
        for (String id : List.of("events", "price", "protection", "route", "amenities", "trip", "concierge", "favorites")) {
            assertTrue(scene(first, id).ready(), id + ": " + first);
        }
        assertFalse(scene(first, "honesty").ready(), "the model has not read the new listings");
        assertEquals(LocalDate.now().plusDays(12), first.concertDate());

        long maple = room("Demo: Maple Yard Studio");
        long heat = room("Demo: Sunny Top Floor near Cascade");
        long cabin = room("Parz Lake Cabin");
        Map<String, Object> original = jdbc.queryForMap("SELECT room_price, room_description, event_protection, review_count, avg_rating FROM rooms WHERE id = ?", maple);
        long user5 = userRepository.findByEmail("seed.user05@armastay.local").orElseThrow().getId();
        long concert = event("Demo: Concierge — Symphonic Evening");
        // What a rehearsal leaves behind.
        long stay = booking(user5, maple, first.concertDate(), first.concertDate().plusDays(1), concert, "REHEARSAL1", "pi_test_1");
        jdbc.update("INSERT INTO itineraries (guest_id, status, adults) VALUES (?, 'CONFIRMED', 3)", user5);
        booking(user5, cabin, LocalDate.now().plusDays(1), LocalDate.now().plusDays(6), null, "REHEARSAL2", null);
        long history = booking(user5, cabin, LocalDate.now().minusDays(30), null, null, "SEED-DB-TEST", null);
        jdbc.update("UPDATE rooms SET room_price = 999, room_description = 'edited', event_protection = FALSE, "
                + "moderation_status = 'PENDING' WHERE id = ?", maple);
        jdbc.update("DELETE FROM reviews WHERE room_id = ? AND user_id = ?", maple, user5);
        jdbc.update("INSERT INTO reviews (rating, comment, created_at, user_id, room_id) VALUES (1, 'rehearsal', NOW(), ?, ?)", user5, maple);
        jdbc.update("UPDATE reviews SET created_at = '2020-01-01' WHERE room_id = ?", heat);
        jdbc.update("DELETE FROM room_amenities WHERE room_id = ? AND code = 'AIR_CONDITIONING'", heat);
        jdbc.update("UPDATE events SET status = 'CANCELLED' WHERE is_demo = TRUE");
        jdbc.update("DELETE FROM favorites WHERE user_id = ?", user5);

        DemoResetService.Result again = reset();

        for (String id : List.of("events", "price", "protection", "route", "amenities", "trip", "concierge", "favorites")) {
            assertTrue(scene(again, id).ready(), id + ": " + again);
        }
        assertEquals(LocalDate.now().plusDays(12), again.concertDate());
        assertEquals(0, count("SELECT COUNT(*) FROM bookings WHERE id = " + stay));
        assertEquals(1, count("SELECT COUNT(*) FROM bookings WHERE id = " + history), "the seeded history stays");
        assertEquals(0, count("SELECT COUNT(*) FROM itineraries WHERE guest_id = " + user5));
        assertEquals(original, jdbc.queryForMap("SELECT room_price, room_description, event_protection, review_count, avg_rating FROM rooms WHERE id = ?", maple));
        assertEquals(0, count("SELECT COUNT(*) FROM reviews WHERE room_id = " + maple + " AND comment = 'rehearsal'"));
        assertEquals(0, count("SELECT COUNT(*) FROM reviews WHERE room_id = " + heat + " AND created_at < '2021-01-01'"));
        assertEquals(5, count("SELECT COUNT(*) FROM favorites WHERE user_id = " + user5) + missingCatalogFavorite());
        assertEquals(1, again.warnings().stream().filter(item -> item.code().equals("TEST_PAYMENTS")).count());
        assertTrue(again.warnings().stream().anyMatch(item -> item.code().equals("HONESTY_BUSY")), "the mocked backfill is busy");

        when(backfill.tryStart()).thenReturn(true);
        assertTrue(reset().modelQueued().contains("Demo: Тихая квартира у Каскада"));
    }

    @Test
    void withALiveStripeKeyPaidDemoBookingsStopTheResetBeforeAnyChange() {
        reset();
        long user5 = userRepository.findByEmail("seed.user05@armastay.local").orElseThrow().getId();
        long paid = booking(user5, room("Parz Lake Cabin"), LocalDate.now().plusDays(40), null, null, "PAIDLIVE01", "pi_live_1");
        int favorites = count("SELECT COUNT(*) FROM favorites WHERE user_id = " + user5);
        // Never a real key: only the prefix matters.
        DemoResetService live = context("not-a-test-key").getBean(DemoResetService.class);
        assertThrows(IllegalStateException.class, () -> live.reset(live.database()));
        assertEquals(1, count("SELECT COUNT(*) FROM bookings WHERE id = " + paid));
        assertEquals(favorites, count("SELECT COUNT(*) FROM favorites WHERE user_id = " + user5));
    }

    @Test
    void withoutTheExactDatabaseNameNothingChangesAndThePreviewIsWhatTheResetRemoves() {
        reset();
        long user5 = userRepository.findByEmail("seed.user05@armastay.local").orElseThrow().getId();
        long maple = room("Demo: Maple Yard Studio");
        User guest = guest("real-guest");
        Room own = listing("Yerevan", PropertyKind.HOUSE, "Apartment", "77", 40.18, 44.51);
        // One row of every kind the reset removes, also by cascade.
        long stay = booking(user5, maple, LocalDate.now().plusDays(30), null, event("Demo: Gyumri Craft Festival"), "REHEARSAL3", "pi_test_3");
        jdbc.update("INSERT INTO event_protection_cases (booking_id, event_id, kind, offered_options, decide_by) "
                + "VALUES (?, ?, 'CANCELLED', '[\"REFUND\"]', ?)", stay, event("Demo: Gyumri Craft Festival"), LocalDate.now());
        jdbc.update("INSERT INTO itineraries (guest_id, status, adults) VALUES (?, 'CANCELLED', 2)", user5);
        long route = jdbc.queryForObject("SELECT MAX(id) FROM itineraries WHERE guest_id = ?", Long.class, user5);
        jdbc.update("INSERT INTO itinerary_legs (itinerary_id, seq, place, room_id, check_in, check_out, price_total) "
                + "VALUES (?, 1, 'Yerevan', ?, ?, ?, 90)", route, maple, LocalDate.now(), LocalDate.now().plusDays(2));
        jdbc.update("INSERT INTO itinerary_saga_steps (itinerary_id, step, outcome) VALUES (?, 'HOLD', 'DONE')", route);
        jdbc.update("INSERT INTO stay_blocks (room_id, start_date, end_date, reason, created_at) VALUES (?, ?, ?, 'OTHER', NOW())",
                maple, LocalDate.now().plusDays(50), LocalDate.now().plusDays(52));
        // One review per guest and listing: the rehearsal one takes the place of the seeded one.
        jdbc.update("DELETE FROM reviews WHERE room_id = ? AND user_id = ?", maple, user5);
        jdbc.update("INSERT INTO reviews (rating, comment, created_at, user_id, room_id) VALUES (1, 'rehearsal', NOW(), ?, ?)", user5, maple);
        // Events that must not be counted: one for somebody's booking, one for somebody's open suggestion.
        booking(guest.getId(), own.getId(), LocalDate.now().plusDays(80), null, event("Demo: Yerevan Winter Jazz Night"), "REAL000009", null);
        price(own.getId(), LocalDate.now().plusDays(80), "SUGGESTED", event("Demo: Republican Stadium Cup Final"));

        DemoResetService.Preview preview = service.preview();
        assertTrue(preview.database().contains("it") && preview.database().equals(jdbc.queryForObject("SELECT DATABASE()", String.class)));
        assertEquals(1, preview.testPayments());
        for (String kind : List.of("cases", "routes", "routeLegs", "routeSteps", "bookings", "favorites", "prices", "blocks", "reviews", "events")) {
            assertTrue(preview.rows().get(kind) > 0, kind + ": " + preview);
        }
        assertEquals(preview.total(), preview.rows().values().stream().mapToInt(Integer::intValue).sum());

        for (String wrong : new String[]{null, "", "hotel_booking_db", preview.database().toUpperCase(), preview.database() + " ", "yes"}) {
            assertThrows(IllegalArgumentException.class, () -> service.reset(wrong), String.valueOf(wrong));
        }
        assertEquals(preview, service.preview(), "neither the refusals nor the preview changed anything");

        assertEquals(preview.rows(), service.reset(preview.database()).removed(), "the confirmed numbers are the removed rows");
    }

    // ---------------------------------------------------------------- helpers

    /** The throwaway test database: MySqlDbTestBase refuses any other. */
    private DemoResetService.Result reset() {
        return service.reset(service.database());
    }

    /** The fifth favorite is a catalog listing in Dilijan, which this database does not have. */
    private static int missingCatalogFavorite() {
        return 1;
    }

    /** Every column of every row that belongs to these people or listings, and of the events they depend on. */
    private Map<String, String> others(User guest, User host, User lookalike, List<Long> rooms, List<Long> events) {
        String users = "(" + guest.getId() + "," + host.getId() + "," + lookalike.getId() + ")";
        String own = rooms.stream().map(String::valueOf).collect(Collectors.joining(",", "(", ")"));
        String kept = events.stream().map(String::valueOf).collect(Collectors.joining(",", "(", ")"));
        Map<String, String> queries = new LinkedHashMap<>();
        queries.put("users", "SELECT * FROM users WHERE id IN " + users);
        queries.put("bookings", "SELECT * FROM bookings WHERE user_id IN " + users);
        queries.put("cases", "SELECT c.* FROM event_protection_cases c JOIN bookings b ON b.id = c.booking_id WHERE b.user_id IN " + users);
        queries.put("itineraries", "SELECT * FROM itineraries WHERE guest_id IN " + users);
        queries.put("legs", "SELECT l.* FROM itinerary_legs l JOIN itineraries i ON i.id = l.itinerary_id WHERE i.guest_id IN " + users);
        queries.put("favorites", "SELECT * FROM favorites WHERE user_id IN " + users);
        queries.put("reviews", "SELECT * FROM reviews WHERE user_id IN " + users);
        queries.put("threads", "SELECT * FROM host_threads WHERE guest_id IN " + users);
        queries.put("rooms", "SELECT * FROM rooms WHERE id IN " + own);
        queries.put("prices", "SELECT * FROM price_adjustments WHERE room_id IN " + own);
        queries.put("blocks", "SELECT * FROM stay_blocks WHERE room_id IN " + own);
        queries.put("amenities", "SELECT * FROM room_amenities WHERE room_id IN " + own);
        queries.put("events", "SELECT * FROM events WHERE id IN " + kept);
        Map<String, String> rows = new LinkedHashMap<>();
        queries.forEach((what, query) -> {
            List<Map<String, Object>> found = jdbc.queryForList(query + " ORDER BY 1");
            assertFalse(found.isEmpty(), what + ": the test must have something to compare");
            rows.put(what, found.toString());
        });
        return rows;
    }

    private long booking(long user, long room, LocalDate in, LocalDate out, Long event, String code, String payment) {
        jdbc.update("INSERT INTO bookings (check_in_date, check_out_date, num_of_adults, num_of_children, total_num_of_guest, "
                        + "booking_confirmation_code, total_price, user_id, room_id, status, created_at, linked_event_id, payment_intent_id) "
                        + "VALUES (?, ?, 2, 0, 2, ?, 100, ?, ?, 'CONFIRMED', NOW(), ?, ?)",
                in, out == null ? in.plusDays(2) : out, code, user, room, event, payment);
        return jdbc.queryForObject("SELECT id FROM bookings WHERE booking_confirmation_code = ?", Long.class, code);
    }

    private void price(long room, LocalDate night, String status, long event) {
        jdbc.update("INSERT INTO price_adjustments (room_id, stay_date, base_price, multiplier, suggested_price, status, event_id) "
                + "VALUES (?, ?, 77, 1.20, 92, ?, ?)", room, night, status, event);
    }

    private long room(String name) {
        return jdbc.queryForObject("SELECT r.id FROM rooms r JOIN users u ON u.id = r.owner_id "
                + "WHERE r.is_demo = TRUE AND r.hotel_name = ? AND u.email = ?", Long.class, name, DevSeedPlan.HOST_EMAIL);
    }

    private long event(String title) {
        return jdbc.queryForObject("SELECT MAX(id) FROM events WHERE title = ? AND status = 'APPROVED'", Long.class, title);
    }

    private int count(String query) {
        return jdbc.queryForObject(query, Integer.class);
    }

    private static DemoResetService.Scene scene(DemoResetService.Result result, String id) {
        return result.scenes().stream().filter(scene -> scene.id().equals(id)).findFirst().orElseThrow();
    }
}
