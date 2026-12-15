package com.armastay.db;

import com.armastay.entity.HonestyFlagOverride;
import com.armastay.entity.HonestyOverrideAction;
import com.armastay.entity.HonestyReportStatus;
import com.armastay.entity.ListingClaim;
import com.armastay.entity.ListingHonestyReport;
import com.armastay.entity.MentionStance;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.ReviewAspectMention;
import com.armastay.entity.Room;
import com.armastay.entity.User;
import com.armastay.honesty.HonestyAspect;
import com.armastay.repository.HonestyFlagOverrideRepository;
import com.armastay.repository.ListingClaimRepository;
import com.armastay.repository.ListingHonestyReportRepository;
import com.armastay.repository.ReviewAspectMentionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** HON-1: the honesty tables, their cascades and CHECK constraints on MySQL. */
// JUnit does not inherit this condition from MySqlDbTestBase, so each class repeats it.
@EnabledIfEnvironmentVariable(named = "IT_DB_URL", matches = ".+")
class HonestyDbTest extends MySqlDbTestBase {

    private static final String HASH = "a".repeat(64);

    @Autowired
    private ListingClaimRepository claims;

    @Autowired
    private ReviewAspectMentionRepository mentions;

    @Autowired
    private ListingHonestyReportRepository reports;

    @Autowired
    private HonestyFlagOverrideRepository overrides;

    @Autowired
    private JdbcTemplate jdbc;

    private long review(Room room, User guest, String comment) {
        jdbc.update("INSERT INTO reviews (rating, comment, created_at, user_id, room_id) VALUES (2, ?, NOW(), ?, ?)",
                comment, guest.getId(), room.getId());
        return jdbc.queryForObject("SELECT MAX(id) FROM reviews WHERE room_id = ?", Long.class, room.getId());
    }

    @Test
    void entitiesRoundTripAndDeletingAReviewRemovesItsMentions() {
        Room room = listing("Dilijan", PropertyKind.HOUSE, "House", "70", 40.74, 44.86);
        User guest = guest("honesty");

        ListingClaim claim = new ListingClaim();
        claim.setRoomId(room.getId());
        claim.setAspect(HonestyAspect.NOISE);
        claim.setClaimText("Quiet street");
        claim.setSourceQuote("тихая улица");
        claim.setDescriptionHash(HASH);
        claims.save(claim);

        long reviewId = review(room, guest, "Очень шумно ночью");
        ReviewAspectMention mention = new ReviewAspectMention();
        mention.setReviewId(reviewId);
        mention.setRoomId(room.getId());
        mention.setAspect(HonestyAspect.NOISE);
        mention.setStance(MentionStance.CONTRADICTS);
        mention.setQuote("шумно ночью");
        mention.setReviewHash(HASH);
        mentions.save(mention);

        ListingHonestyReport report = new ListingHonestyReport();
        report.setRoomId(room.getId());
        report.setReportJson("{}");
        report.setHonestyIndex(50);
        report.setPublishAfter(LocalDate.now().plusDays(14));
        report.setGeneratedAt(LocalDateTime.now());
        reports.save(report);

        HonestyFlagOverride reply = new HonestyFlagOverride();
        reply.setRoomId(room.getId());
        reply.setAspect(HonestyAspect.NOISE);
        reply.setAction(HonestyOverrideAction.HOST_REPLY);
        reply.setText("We installed new windows.");
        reply.setUserId(guest.getId());
        overrides.save(reply);

        assertEquals(1, claims.findByRoomIdOrderByIdAsc(room.getId()).size());
        assertEquals(MentionStance.CONTRADICTS, mentions.findByRoomId(room.getId()).get(0).getStance());
        assertEquals(HonestyReportStatus.DRAFT_FOR_HOST, reports.findById(room.getId()).orElseThrow().getStatus());
        assertTrue(overrides.findFirstByRoomIdAndAspectAndActionOrderByCreatedAtDesc(
                room.getId(), HonestyAspect.NOISE, HonestyOverrideAction.HOST_REPLY).isPresent());

        jdbc.update("INSERT INTO review_tagging_state (review_id, room_id, review_hash, mention_count) VALUES (?, ?, ?, 1)",
                reviewId, room.getId(), HASH);

        jdbc.update("DELETE FROM reviews WHERE id = ?", reviewId);

        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM review_tagging_state WHERE review_id = ?", Integer.class, reviewId),
                "the tag-once marker goes with the review");

        assertTrue(mentions.findByReviewId(reviewId).isEmpty(), "ON DELETE CASCADE from reviews");
        assertEquals(1, claims.findByRoomIdOrderByIdAsc(room.getId()).size(), "the claims stay");
    }

    @Test
    void databaseRejectsUnknownAspectsStancesStatusesAndIndexOutOfRange() {
        Room room = listing("Goris", PropertyKind.HOTEL, "Standard", "60", 39.51, 46.34);
        long reviewId = review(room, guest("checks"), "ok");

        assertThrows(Exception.class, () -> jdbc.update(
                "INSERT INTO listing_claims (room_id, aspect, claim_text, source_quote, description_hash) VALUES (?, 'POOL', 'x', 'x', ?)",
                room.getId(), HASH));
        assertThrows(Exception.class, () -> jdbc.update(
                "INSERT INTO review_aspect_mentions (review_id, room_id, aspect, stance, quote, review_hash) VALUES (?, ?, 'WIFI', 'MAYBE', 'x', ?)",
                reviewId, room.getId(), HASH));
        assertThrows(Exception.class, () -> jdbc.update(
                "INSERT INTO listing_honesty_reports (room_id, honesty_index, report_json) VALUES (?, 101, '{}')", room.getId()));
        assertThrows(Exception.class, () -> jdbc.update(
                "INSERT INTO listing_honesty_reports (room_id, report_json, status) VALUES (?, '{}', 'HIDDEN')", room.getId()));
        assertThrows(Exception.class, () -> jdbc.update(
                "INSERT INTO honesty_flag_overrides (room_id, aspect, action) VALUES (?, 'NOISE', 'DELETED')", room.getId()));
    }
}
