package com.armastay.db;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.ai.client.AiToolNames;
import com.armastay.ai.tools.AiToolExecutor;
import com.armastay.entity.HonestyReportStatus;
import com.armastay.entity.ListingHonestyAspect;
import com.armastay.entity.ListingHonestyReport;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;
import com.armastay.honesty.ClaimStatus;
import com.armastay.honesty.HonestyAggregator;
import com.armastay.honesty.HonestyAspect;
import com.armastay.repository.ListingHonestyAspectRepository;
import com.armastay.repository.ListingHonestyReportRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** CON-3: the real tools on MySQL — evidence numbers, refuted listings, the blocking condition, get_listing_honesty. */
@EnabledIfEnvironmentVariable(named = "IT_DB_URL", matches = ".+")
class ConciergeEvidenceDbTest extends MySqlDbTestBase {

    private static final String TOWN = "Kapan";

    @Autowired
    private AiToolExecutor tools;
    @Autowired
    private ListingHonestyReportRepository reports;
    @Autowired
    private ListingHonestyAspectRepository aspects;
    @Autowired
    private ObjectMapper mapper;
    @Autowired
    private JdbcTemplate jdbc;

    private final List<Long> created = new ArrayList<>();

    @AfterEach
    void hideListings() {
        created.forEach(id -> jdbc.update("UPDATE rooms SET moderation_status = 'REJECTED' WHERE id = ?", id));
    }

    @Test
    void confirmedCardsCarryNumbersAndTheRefutedOneIsNamed() throws Exception {
        Room quiet = house("Quiet House", HonestyReportStatus.PUBLISHED, ClaimStatus.CONFIRMED, 4, 0);
        Room noisy = house("Noisy House", HonestyReportStatus.PUBLISHED, ClaimStatus.CONTRADICTED, 1, 3);
        house("Draft House", HonestyReportStatus.DRAFT_FOR_HOST, ClaimStatus.CONTRADICTED, 0, 3);

        JsonNode data = call(AiToolNames.SEARCH_ROOMS, Map.of("city", TOWN, "confirmedAspects", List.of("NOISE")));

        assertEquals(1, data.path("rooms").size());
        JsonNode card = data.path("rooms").get(0);
        assertEquals(quiet.getId(), card.path("id").asLong());
        assertEquals(4, card.path("evidence").path("proofs").get(0).path("confirmed").asInt());
        assertEquals(4, card.path("evidence").path("proofs").get(0).path("total").asInt());
        assertTrue(card.path("evidence").path("venueKm").isNull(), "no event in this search");
        assertEquals(1, data.path("excludedContradicted").size(), "the draft is not revealed: " + data);
        JsonNode excluded = data.path("excludedContradicted").get(0);
        assertEquals(noisy.getId(), excluded.path("roomId").asLong());
        assertEquals(3, excluded.path("contradicting").asInt());
        assertEquals(4, excluded.path("total").asInt());

        JsonNode plain = call(AiToolNames.SEARCH_ROOMS, Map.of("city", TOWN));
        for (JsonNode room : plain.path("rooms")) {
            assertFalse(room.has("evidence"), "nothing was asked to be checked");
            assertEquals(room.path("id").asLong() == noisy.getId(), room.has("honestyFlags"), "a published flag is always shown");
        }
        assertFalse(plain.has("excludedContradicted"));
    }

    @Test
    void theBlockingConditionIsNamedWithTheRealCountAndNoOtherTownIsOffered() throws Exception {
        Room quiet = house("Quiet", HonestyReportStatus.PUBLISHED, ClaimStatus.CONFIRMED, 3, 0);
        house("Unknown 1", null, null, 0, 0);
        house("Unknown 2", null, null, 0, 0);
        jdbc.update("UPDATE rooms SET event_protection = TRUE WHERE id <> ? AND city = ?", quiet.getId(), TOWN);

        JsonNode data = call(AiToolNames.SEARCH_ROOMS, Map.of("city", TOWN,
                "confirmedAspects", List.of("NOISE"), "eventProtection", true));

        assertEquals(0, data.path("rooms").size());
        assertFalse(data.has("fallbackSearch"));
        // Without "quiet": the 2 protected ones. Without "protection": the 1 quiet one.
        assertEquals("confirmedAspects", data.path("relaxation").path("field").asText());
        assertEquals("NOISE", data.path("relaxation").path("value").asText());
        assertEquals(2, data.path("relaxation").path("count").asInt());
        JsonNode relaxed = call(AiToolNames.SEARCH_ROOMS, Map.of("city", TOWN, "eventProtection", true));
        assertEquals(2, relaxed.path("rooms").size(), "the promised count is what the next search gives");
        assertTrue(relaxed.path("rooms").get(0).path("evidence").path("protection").asBoolean());
    }

    @Test
    void getListingHonestyShowsOnlyThePublishedReport() throws Exception {
        Room room = house("Loft", null, null, 0, 0);
        assertFalse(call(AiToolNames.GET_LISTING_HONESTY, Map.of("roomId", room.getId())).path("published").asBoolean());

        Map<String, Object> stored = new LinkedHashMap<>();
        stored.put("descriptionHash", "x");
        stored.put("honestyIndex", 50);
        stored.put("claims", List.of(
                new HonestyAggregator.ClaimResult(HonestyAspect.WIFI, "fast", "fast", ClaimStatus.CONFIRMED, 3, 0, 3, 0,
                        List.of(), false, false, null),
                new HonestyAggregator.ClaimResult(HonestyAspect.NOISE, "quiet", "quiet", ClaimStatus.CONTRADICTED, 1, 3, 1, 3,
                        List.of(new HonestyAggregator.Quote("loud bar", null), new HonestyAggregator.Quote("noisy", null)), false, true, null)));
        stored.put("unpromised", List.of());
        ListingHonestyReport report = report(room, HonestyReportStatus.DRAFT_FOR_HOST);
        report.setHonestyIndex(50);
        report.setReportJson(mapper.writeValueAsString(stored));
        reports.saveAndFlush(report);
        assertFalse(call(AiToolNames.GET_LISTING_HONESTY, Map.of("roomId", room.getId())).path("published").asBoolean(),
                "a draft is only for the host");

        report.setStatus(HonestyReportStatus.PUBLISHED);
        reports.saveAndFlush(report);
        JsonNode data = call(AiToolNames.GET_LISTING_HONESTY, Map.of("roomId", room.getId()));
        assertEquals(50, data.path("honestyIndex").asInt());
        assertEquals(3, data.path("confirmed").get(0).path("supporting").asInt());
        assertEquals("loud bar", data.path("contradicted").get(0).path("quote").asText(), "one quote at most");

        jdbc.update("UPDATE rooms SET moderation_status = 'PENDING' WHERE id = ?", room.getId());
        JsonNode hidden = mapper.readTree(tools.executeAsJson(AiToolNames.GET_LISTING_HONESTY, "{\"roomId\":" + room.getId() + "}"));
        assertFalse(hidden.path("success").asBoolean());
    }

    private JsonNode call(String tool, Map<String, Object> arguments) throws Exception {
        JsonNode root = mapper.readTree(tools.executeAsJson(tool, mapper.writeValueAsString(arguments)));
        assertTrue(root.path("success").asBoolean(), root.toString());
        return root.path("data");
    }

    private Room house(String name, HonestyReportStatus status, ClaimStatus noise, int supporting, int contradicting) {
        Room room = listing(TOWN, PropertyKind.HOUSE, "House", "60", 39.2075, 46.4058);
        room.setHotelName(name);
        room = roomRepository.save(room);
        created.add(room.getId());
        if (status != null) {
            reports.saveAndFlush(report(room, status));
            aspects.save(new ListingHonestyAspect(room.getId(), HonestyAspect.NOISE, noise, supporting, contradicting,
                    noise == ClaimStatus.CONTRADICTED));
        }
        return room;
    }

    private static ListingHonestyReport report(Room room, HonestyReportStatus status) {
        ListingHonestyReport report = new ListingHonestyReport();
        report.setRoomId(room.getId());
        report.setReportJson("{}");
        report.setStatus(status);
        report.setGeneratedAt(LocalDateTime.now());
        return report;
    }
}
