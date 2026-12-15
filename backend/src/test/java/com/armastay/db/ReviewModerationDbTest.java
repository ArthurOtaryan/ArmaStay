package com.armastay.db;

import com.armastay.dto.Response;
import com.armastay.entity.ListingReviewBurst;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;
import com.armastay.entity.User;
import com.armastay.honesty.ClaimStatus;
import com.armastay.honesty.HonestyAspect;
import com.armastay.honesty.HonestyReportService;
import com.armastay.repository.ListingReviewBurstRepository;
import com.armastay.service.interfaces.IReviewTrustService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** TRU-4 on MySQL: a wave holds only the new flag, disputes and their limits, admin decisions change the verdict. */
@EnabledIfEnvironmentVariable(named = "IT_DB_URL", matches = ".+")
@TestPropertySource(properties = "honesty.host-grace-days=0")
class ReviewModerationDbTest extends MySqlDbTestBase {

    @Autowired
    private IReviewTrustService service;
    @Autowired
    private HonestyReportService reports;
    @Autowired
    private ListingReviewBurstRepository bursts;
    @Autowired
    private JdbcTemplate jdbc;

    private Room room(User host) {
        Room room = listing("Stepanavan", PropertyKind.HOUSE, "House", "60", 41.01, 44.38);
        room.setOwner(host);
        room = roomRepository.save(room);
        for (String aspect : List.of("NOISE", "WIFI")) {
            jdbc.update("INSERT INTO listing_claims (room_id, aspect, claim_text, source_quote, description_hash) "
                    + "VALUES (?, ?, 'promise', 'promise', ?)", room.getId(), aspect, "a".repeat(64));
        }
        return room;
    }

    private long review(Room room, int rating, int daysAgo, String aspect, String stance) {
        User author = guest("author");
        jdbc.update("INSERT INTO reviews (rating, comment, created_at, user_id, room_id) VALUES (?, 'text', ?, ?, ?)",
                rating, LocalDateTime.now().minusDays(daysAgo).plusMinutes(5), author.getId(), room.getId());
        Long id = jdbc.queryForObject("SELECT MAX(id) FROM reviews WHERE room_id = ?", Long.class, room.getId());
        jdbc.update("INSERT INTO review_aspect_mentions (review_id, room_id, aspect, stance, quote, review_hash) "
                + "VALUES (?, ?, ?, ?, 'quote', ?)", id, room.getId(), aspect, stance, "c".repeat(64));
        return id;
    }

    private ClaimStatus status(HonestyReportService.StoredReport report, HonestyAspect aspect) {
        return report.claims().stream().filter(claim -> claim.aspect() == aspect).findFirst().orElseThrow().status();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> data(Response response) {
        assertEquals(200, response.getStatusCode(), response.getMessage());
        return (Map<String, Object>) response.getData();
    }

    @Test
    @SuppressWarnings("unchecked")
    void aWaveHoldsOnlyTheNewFlagUntilTheAdminHasChecked() {
        User host = guest("host");
        User admin = guest("admin");
        Room room = room(host);
        // An older, honest flag about Wi-Fi: the wave must not hide it.
        review(room, 3, 60, "WIFI", "CONTRADICTS");
        review(room, 3, 50, "WIFI", "CONTRADICTS");
        reports.reaggregate(room.getId());
        for (int i = 1; i <= 3; i++) {
            review(room, 1, i, "NOISE", "CONTRADICTS");
        }

        HonestyReportService.StoredReport held = reports.reaggregate(room.getId()).orElseThrow();
        assertEquals(ClaimStatus.NO_DATA, status(held, HonestyAspect.NOISE));
        assertEquals(Set.of(HonestyAspect.NOISE), held.heldFlags());
        Map<String, Object> guest = reports.guestView(room.getId(), "en").orElseThrow();
        List<Map<String, Object>> shown = (List<Map<String, Object>>) guest.get("contradicted");
        assertEquals(List.of("WIFI"), shown.stream().map(row -> row.get("aspect")).toList(), "the old flag stays public");

        org.mockito.Mockito.verify(emailService, org.mockito.Mockito.times(1)).sendEventProtectionNotice(
                org.mockito.ArgumentMatchers.argThat(user -> user != null && host.getId().equals(user.getId())),
                org.mockito.ArgumentMatchers.eq("Проверяем необычную волну отзывов"), org.mockito.ArgumentMatchers.anyList());
        Map<String, Object> hostView = data(service.hostView(host, room.getId(), "ru"));
        assertNotNull(hostView.get("burst"));
        assertEquals(List.of("Тишина / шум"), hostView.get("heldFlags"));
        assertFalse(hostView.toString().contains("weight") || hostView.toString().contains("BURST"), hostView.toString());

        Map<String, Object> queue = data(service.adminQueue("en"));
        Map<String, Object> wave = ((List<Map<String, Object>>) queue.get("bursts")).stream()
                .filter(row -> room.getId().equals(row.get("roomId"))).findFirst().orElseThrow();
        assertEquals(3, wave.get("negativeCount"));

        data(service.closeBurst(admin, room.getId(), "real guests, checked"));
        ListingReviewBurst closed = bursts.findById(room.getId()).orElseThrow();
        assertFalse(closed.isOpen());
        assertEquals(admin.getId(), closed.getClosedBy());
        assertEquals(Set.of(HonestyAspect.NOISE, HonestyAspect.WIFI), reports.flaggedAspects(room.getId()));
        assertTrue(reports.heldFlags(room.getId()).isEmpty());
        HonestyReportService.StoredReport again = reports.reaggregate(room.getId()).orElseThrow();
        assertEquals(ClaimStatus.CONTRADICTED, status(again, HonestyAspect.NOISE), "the same reviews are not a new wave");
        assertEquals(404, service.closeBurst(admin, room.getId(), "").getStatusCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    void disputesAreLimitedAndTheAdminsDecisionChangesTheVerdict() {
        User host = guest("host");
        User admin = guest("admin");
        Room room = room(host);
        long first = review(room, 2, 40, "NOISE", "CONTRADICTS");
        long second = review(room, 2, 50, "NOISE", "CONTRADICTS");
        long third = review(room, 2, 60, "WIFI", "CONTRADICTS");
        long fourth = review(room, 2, 70, "WIFI", "CONTRADICTS");
        long praise = review(room, 5, 80, "NOISE", "SUPPORTS");
        assertEquals(ClaimStatus.CONTRADICTED, status(reports.reaggregate(room.getId()).orElseThrow(), HonestyAspect.NOISE));

        assertEquals(404, service.dispute(guest("other"), room.getId(), first, "not mine").getStatusCode());
        assertEquals(404, service.hostView(guest("other"), room.getId(), "en").getStatusCode());
        assertEquals(404, service.dispute(host, room.getId(), 999_999_999L, "x").getStatusCode());
        assertEquals(409, service.dispute(host, room.getId(), praise, "x").getStatusCode(), "not part of a flag");
        assertEquals(400, service.dispute(host, room.getId(), first, "   ").getStatusCode());
        assertEquals(400, service.dispute(host, room.getId(), first, "x".repeat(501)).getStatusCode());

        Map<String, Object> afterFirst = data(service.dispute(host, room.getId(), first, "This guest never stayed here"));
        assertEquals(2L, afterFirst.get("disputesLeft"));
        assertEquals(409, service.dispute(host, room.getId(), first, "again").getStatusCode());
        data(service.dispute(host, room.getId(), second, "x"));
        data(service.dispute(host, room.getId(), third, "x"));
        assertEquals(429, service.dispute(host, room.getId(), fourth, "x").getStatusCode());

        Map<String, Object> dispute = ((List<Map<String, Object>>) data(service.adminQueue("en")).get("disputes")).stream()
                .filter(row -> room.getId().equals(row.get("roomId"))).findFirst().orElseThrow();
        assertEquals("This guest never stayed here", dispute.get("text"));
        assertFalse(dispute.toString().toLowerCase().contains("hash") || dispute.toString().contains("fingerprint"));

        assertEquals(400, service.decide(admin, first, false, " ").getStatusCode());
        assertEquals(400, service.decide(admin, first, null, "reason").getStatusCode());
        assertEquals(404, service.decide(admin, 999_999_999L, true, "reason").getStatusCode());
        data(service.decide(admin, first, false, "no stay behind it"));
        HonestyReportService.StoredReport excluded = reports.reaggregate(room.getId()).orElseThrow();
        assertEquals(ClaimStatus.DISPUTED, status(excluded, HonestyAspect.NOISE));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM reviews WHERE id = ?", Integer.class, first), "the review stays");
        Map<String, Object> row = ((List<Map<String, Object>>) data(service.hostView(host, room.getId(), "en")).get("reviews")).stream()
                .filter(item -> item.get("reviewId").equals(first)).findFirst().orElseThrow();
        assertEquals("EXCLUDED", row.get("dispute"));
        assertEquals("no stay behind it", row.get("disputeReason"));

        data(service.decide(admin, first, true, "found the stay"));
        assertEquals(ClaimStatus.CONTRADICTED, status(reports.reaggregate(room.getId()).orElseThrow(), HonestyAspect.NOISE));
        Map<String, Object> summary = ((List<Map<String, Object>>) data(service.adminRoom(room.getId())).get("reviews")).stream()
                .filter(item -> item.get("reviewId").equals(first)).findFirst().orElseThrow();
        assertEquals(2, ((List<?>) summary.get("decisions")).size(), "the journal keeps both decisions");
        assertTrue(((List<?>) summary.get("flags")).contains("COUNTED_BY_ADMIN"));
        assertNull(data(service.hostView(host, room.getId(), "en")).get("burst"));
    }
}
