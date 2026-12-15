package com.armastay.db;

import com.armastay.amenities.AmenityService;
import com.armastay.entity.MentionStance;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.ReviewAspectMention;
import com.armastay.entity.Room;
import com.armastay.entity.User;
import com.armastay.honesty.ClaimStatus;
import com.armastay.honesty.HonestyAggregator;
import com.armastay.honesty.HonestyAspect;
import com.armastay.honesty.HonestyReportService;
import com.armastay.repository.ReviewAspectMentionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** AMN-6 on MySQL: ticked air conditioning + guests who complain about the heat = an honesty flag, no model involved. */
@EnabledIfEnvironmentVariable(named = "IT_DB_URL", matches = ".+")
class AmenityHonestyDbTest extends MySqlDbTestBase {

    private static final String HASH = "a".repeat(64);

    @Autowired
    private AmenityService amenityService;
    @Autowired
    private HonestyReportService reportService;
    @Autowired
    private ReviewAspectMentionRepository mentions;
    @Autowired
    private JdbcTemplate jdbc;

    private void complaint(Room room, String comment, String quote, MentionStance stance) {
        User guest = guest("amn6");
        jdbc.update("INSERT INTO reviews (rating, comment, created_at, user_id, room_id) VALUES (2, ?, NOW(), ?, ?)",
                comment, guest.getId(), room.getId());
        Long reviewId = jdbc.queryForObject("SELECT MAX(id) FROM reviews WHERE room_id = ?", Long.class, room.getId());
        ReviewAspectMention mention = new ReviewAspectMention();
        mention.setReviewId(reviewId);
        mention.setRoomId(room.getId());
        mention.setAspect(HonestyAspect.HEATING_COOLING);
        mention.setStance(stance);
        mention.setQuote(quote);
        mention.setReviewHash(HASH);
        mentions.save(mention);
    }

    @Test
    void tickedAirConditioningAndHeatComplaintsGiveAFlag() {
        Room room = listing("Yerevan", PropertyKind.HOUSE, "House", "65", 40.18, 44.51);
        amenityService.replace(room.getId(), Map.of("AIR_CONDITIONING", "ALL_ROOMS"));
        complaint(room, "Кондиционера не было, ночью +32.", "Кондиционера не было", MentionStance.CONTRADICTS);
        complaint(room, "The AC never worked, we could not sleep in the heat.", "The AC never worked", MentionStance.CONTRADICTS);

        HonestyReportService.StoredReport report = reportService.reaggregate(room.getId()).orElseThrow();

        HonestyAggregator.ClaimResult claim = report.claims().stream()
                .filter(item -> item.aspect() == HonestyAspect.HEATING_COOLING).findFirst().orElseThrow();
        assertEquals(ClaimStatus.CONTRADICTED, claim.status());
        assertTrue(claim.fromAmenity());
        assertEquals(java.util.List.of("AIR_CONDITIONING"), claim.amenities());
        assertTrue(claim.visibleToGuests(), "the flag reaches guests after the host grace period");
    }

    @Test
    void withoutTheTickTheSameComplaintsAreOnlyHostNotes() {
        Room room = listing("Yerevan", PropertyKind.HOUSE, "House", "66", 40.18, 44.51);
        complaint(room, "Жарко, кондиционера нет", "кондиционера нет", MentionStance.CONTRADICTS);
        complaint(room, "Too hot", "Too hot", MentionStance.CONTRADICTS);

        HonestyReportService.StoredReport report = reportService.reaggregate(room.getId()).orElseThrow();

        assertTrue(report.claims().isEmpty(), "nothing promised, nothing contradicted");
        assertEquals(HonestyAspect.HEATING_COOLING, report.unpromised().get(0).aspect());
    }
}
