package com.armastay.db;

import com.armastay.entity.Booking;
import com.armastay.entity.BookingSignal;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.ReviewTrust;
import com.armastay.entity.Room;
import com.armastay.entity.User;
import com.armastay.honesty.ClaimStatus;
import com.armastay.honesty.HonestyReportService;
import com.armastay.repository.BookingRepository;
import com.armastay.repository.BookingSignalRepository;
import com.armastay.trust.ReviewTrustService;
import com.armastay.trust.TrustProperties;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** TRU-2, TRU-3 on MySQL: real stays, owners and signals → weights, clusters and the honesty verdict. */
@EnabledIfEnvironmentVariable(named = "IT_DB_URL", matches = ".+")
@TestPropertySource(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
class ReviewTrustServiceDbTest extends MySqlDbTestBase {

    @Autowired
    private ReviewTrustService trustService;
    @Autowired
    private HonestyReportService reportService;
    @Autowired
    private com.armastay.trust.ReviewTrustModerationService moderation;
    @Autowired
    private TrustProperties properties;
    @Autowired
    private BookingRepository bookings;
    @Autowired
    private BookingSignalRepository signals;
    @Autowired
    private EntityManagerFactory entityManagerFactory;
    @Autowired
    private JdbcTemplate jdbc;

    @AfterEach
    void on() {
        properties.setEnabled(true);
    }

    private Room house(double lat, double lon) {
        return listing("Sisian", PropertyKind.HOUSE, "House", "60", lat, lon);
    }

    private User author(String label, int accountDaysAgo) {
        User user = guest(label);
        jdbc.update("UPDATE users SET created_at = ? WHERE id = ?", LocalDateTime.now().minusDays(accountDaysAgo), user.getId());
        return userRepository.findById(user.getId()).orElseThrow();
    }

    /** A finished confirmed stay; {@code endedDaysAgo} days ago, booked 5 days before check-in. */
    private Booking stay(Room room, User user, int endedDaysAgo, String card, String device, String ip) {
        Booking booking = new Booking();
        booking.setCheckInDate(LocalDate.now().minusDays(endedDaysAgo + 2));
        booking.setCheckOutDate(LocalDate.now().minusDays(endedDaysAgo));
        booking.setNumOfAdults(1);
        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setBookingConfirmationCode(UUID.randomUUID().toString().substring(0, 12));
        booking.setCreatedAt(Instant.now().minus(endedDaysAgo + 7L, ChronoUnit.DAYS));
        booking.setRoom(room);
        booking.setUser(user);
        booking = bookings.save(booking);
        BookingSignal signal = new BookingSignal();
        signal.setBookingId(booking.getId());
        signal.setCardFingerprint(card);
        signal.setDeviceHash(device);
        signal.setIpHash(ip);
        signal.setCreatedAt(LocalDateTime.now());
        signals.save(signal);
        return booking;
    }

    private long review(Room room, User user, int rating, int daysAgo, String stance) {
        jdbc.update("INSERT INTO reviews (rating, comment, created_at, user_id, room_id) VALUES (?, 'x', ?, ?, ?)",
                rating, LocalDateTime.now().minusDays(daysAgo), user.getId(), room.getId());
        Long id = jdbc.queryForObject("SELECT MAX(id) FROM reviews WHERE room_id = ? AND user_id = ?", Long.class, room.getId(), user.getId());
        if (stance != null) {
            jdbc.update("INSERT INTO review_aspect_mentions (review_id, room_id, aspect, stance, quote, review_hash) "
                    + "VALUES (?, ?, 'NOISE', ?, 'q', ?)", id, room.getId(), stance, "c".repeat(64));
        }
        return id;
    }

    private static String hash(String seed) {
        return (seed + "0".repeat(64)).substring(0, 64);
    }

    @Test
    void factsFromTheDatabaseBecomeWeights() {
        Room room = house(39.52, 46.02);
        User regular = author("regular", 900);
        stay(house(40.9, 44.0), regular, 200, null, null, null);
        stay(room, regular, 20, null, null, null);
        User fresh = author("fresh", 40);
        stay(room, fresh, 10, null, null, null); // booked 17 days ago, 23 days after registration
        User neighbour = author("neighbour", 900);
        Room owned = house(39.53, 46.03);
        owned.setOwner(neighbour);
        roomRepository.save(owned);
        jdbc.update("UPDATE rooms SET approved_at = ? WHERE id = ?", LocalDateTime.now().minusDays(100), owned.getId());
        stay(room, neighbour, 30, null, null, null);
        User laterHost = author("later-host", 900);
        Room later = house(39.53, 46.03);
        later.setOwner(laterHost);
        roomRepository.save(later);
        User farHost = author("far-host", 900);
        Room far = house(40.18, 44.51);
        far.setOwner(farHost);
        roomRepository.save(far);

        long byRegular = review(room, regular, 2, 15, null);
        long byFresh = review(room, fresh, 2, 5, null);
        long byNeighbour = review(room, neighbour, 1, 25, null);
        long byLater = review(room, laterHost, 1, 25, null);
        long byFar = review(room, farHost, 1, 25, null);

        Map<Long, ReviewTrust> trust = trustService.refresh(room.getId());
        assertEquals(List.of(), trust.get(byRegular).getFlags());
        assertEquals(1.0, trust.get(byRegular).getWeight().doubleValue());
        assertEquals(List.of("NEW_ACCOUNT", "FIRST_STAY"), trust.get(byFresh).getFlags());
        assertEquals(0.48, trust.get(byFresh).getWeight().doubleValue(), 1e-9);
        assertTrue(trust.get(byNeighbour).getFlags().contains("COMPETITOR"));
        assertEquals(0, trust.get(byNeighbour).getWeight().signum());
        assertEquals(1.0, trust.get(byLater).getWeight().doubleValue(), "became a host only after the review");
        assertEquals(1.0, trust.get(byFar).getWeight().doubleValue(), "another town is not a competitor");
    }

    @Test
    void aFlagLostOnlyBecauseItsGuestsAreNewWaitsForAnAdminWhoCanConfirmOrRejectIt() {
        Room confirmed = house(39.52, 46.02);
        Room rejected = house(39.52, 46.02);
        for (Room room : List.of(confirmed, rejected)) {
            jdbc.update("INSERT INTO listing_claims (room_id, aspect, claim_text, source_quote, description_hash) "
                    + "VALUES (?, 'NOISE', 'quiet', 'quiet', ?)", room.getId(), "a".repeat(64));
            User regular = author("regular", 900);
            stay(house(40.9, 44.0), regular, 200, null, null, null);
            stay(room, regular, 40, null, null, null);
            review(room, regular, 5, 38, "SUPPORTS");
            List<Long> complaints = new java.util.ArrayList<>();
            for (int daysAgo : new int[]{30, 12}) {
                User fresh = author("newcomer", daysAgo + 12);
                stay(room, fresh, daysAgo, null, null, null);
                complaints.add(review(room, fresh, 2, daysAgo - 2, "CONTRADICTS"));
            }
            HonestyReportService.StoredReport report = reportService.reaggregate(room.getId()).orElseThrow();
            assertEquals(ClaimStatus.DISPUTED, report.claims().get(0).status(), "guests see no flag yet");
            assertEquals(java.util.Set.of(com.armastay.honesty.HonestyAspect.NOISE), report.newcomerFlags());
            assertTrue(reportService.newcomerFlags().containsKey(room.getId()), "the admin sees the listing");

            boolean counts = room == confirmed;
            for (long complaint : counts ? complaints : complaints.subList(0, 1)) {
                moderation.decide(null, complaint, counts, "checked");
            }
            assertTrue(!reportService.newcomerFlags().containsKey(room.getId()), "decided");
            assertEquals(counts ? ClaimStatus.CONTRADICTED : ClaimStatus.DISPUTED,
                    reportService.reaggregate(room.getId()).orElseThrow().claims().get(0).status());
        }
    }

    @Test
    void twoAccountsWithOneCardCannotFlagButTwoIndependentGuestsCan() {
        Room attacked = house(39.52, 46.02);
        Room honest = house(39.52, 46.02);
        for (Room room : List.of(attacked, honest)) {
            jdbc.update("INSERT INTO listing_claims (room_id, aspect, claim_text, source_quote, description_hash) "
                    + "VALUES (?, 'NOISE', 'quiet', 'quiet', ?)", room.getId(), "a".repeat(64));
        }
        for (int i = 0; i < 3; i++) {
            User fake = author("fake" + i, 900);
            stay(attacked, fake, 40 - 10 * i, hash("card-one"), null, null);
            // Ten days apart: only the shared card links them, not a wave (TRU-4 has its own tests).
            review(attacked, fake, 1, 38 - 10 * i, "CONTRADICTS");
        }
        for (int i = 0; i < 2; i++) {
            User real = author("real" + i, 20);
            stay(honest, real, 12 - 5 * i, hash("card-" + i + UUID.randomUUID()), null, null);
            review(honest, real, 2, 2, "CONTRADICTS");
        }

        HonestyReportService.StoredReport attackedReport = reportService.reaggregate(attacked.getId()).orElseThrow();
        assertEquals(ClaimStatus.NO_DATA, attackedReport.claims().get(0).status());
        assertEquals(1, attackedReport.claims().get(0).contradicting());
        assertEquals(2, attackedReport.notIndependent(), "three linked reviews give one vote");
        HonestyReportService.StoredReport honestReport = reportService.reaggregate(honest.getId()).orElseThrow();
        assertEquals(ClaimStatus.CONTRADICTED, honestReport.claims().get(0).status(), "new but independent guests are heard");
        assertEquals(0, honestReport.notIndependent());

        properties.setEnabled(false);
        HonestyReportService.StoredReport off = reportService.reaggregate(attacked.getId()).orElseThrow();
        assertEquals(ClaimStatus.CONTRADICTED, off.claims().get(0).status(), "without the layer the attack works");
        assertEquals(0, off.notIndependent());
    }

    @Test
    void aPopularDeviceDoesNotMergeGuestsAndTheQueryCountIsConstant() {
        String popular = hash("popular-" + UUID.randomUUID());
        String rare = hash("rare-" + UUID.randomUUID());
        Room room = house(39.52, 46.02);
        for (int i = 0; i < 6; i++) {
            User user = author("popular" + i, 900);
            stay(room, user, 100 - i * 5, null, popular, null);
            review(room, user, 4, 2, null);
        }
        assertEquals(6, trustService.refresh(room.getId()).values().stream().map(ReviewTrust::getClusterId).distinct().count());

        Room small = house(39.52, 46.02);
        for (int i = 0; i < 2; i++) {
            User user = author("rare" + i, 900);
            stay(small, user, 60 - i * 5, null, rare, null);
            review(small, user, 4, 2, null);
        }
        Map<Long, ReviewTrust> linked = trustService.refresh(small.getId());
        assertEquals(1, linked.values().stream().map(ReviewTrust::getClusterId).distinct().count());
        assertTrue(linked.values().stream().allMatch(row -> row.getFlags().contains("LINKED_ACCOUNTS")));

        assertEquals(reads(small), reads(room), "the number of queries does not grow with the number of reviews");
    }

    /** SELECT statements of one refresh (the rows themselves are written one by one by Hibernate). */
    private long reads(Room room) {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        trustService.refresh(room.getId());
        return statistics.getQueryExecutionCount();
    }
}
