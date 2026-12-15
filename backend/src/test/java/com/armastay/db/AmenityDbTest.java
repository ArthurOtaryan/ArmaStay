package com.armastay.db;

import com.armastay.amenities.AmenityService;
import com.armastay.dto.AmenityDTO;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** room_amenities / room_amenities_approved on MySQL (AMN-1, AMN-2). */
@EnabledIfEnvironmentVariable(named = "IT_DB_URL", matches = ".+")
class AmenityDbTest extends MySqlDbTestBase {

    @Autowired
    private AmenityService amenityService;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void ticksAreStoredReplacedAndReadInCatalogOrder() {
        Room room = listing("Yerevan", PropertyKind.HOUSE, "House", "70", 40.18, 44.51);
        Map<String, String> ticks = new LinkedHashMap<>();
        ticks.put("PARKING", "FREE");
        ticks.put("WIFI", "100");
        assertTrue(amenityService.replace(room.getId(), ticks));
        assertFalse(amenityService.replace(room.getId(), ticks), "same ticks: no write");

        List<AmenityDTO> stored = amenityService.forRoom(room.getId());
        assertEquals(List.of(new AmenityDTO("WIFI", "100"), new AmenityDTO("PARKING", "FREE")), stored);

        ticks.remove("WIFI");
        ticks.put("KITCHEN", null);
        assertTrue(amenityService.replace(room.getId(), ticks));
        assertEquals(List.of("KITCHEN", "PARKING"), amenityService.forRoom(room.getId()).stream().map(AmenityDTO::getCode).toList());
    }

    @Test
    void snapshotAndDiffSinceApproval() {
        Room room = listing("Yerevan", PropertyKind.HOTEL, "Standard", "60", 40.18, 44.51);
        amenityService.replace(room.getId(), Map.of("WIFI", "50"));
        amenityService.snapshotApproved(room.getId());
        assertEquals(false, amenityService.changesSinceApproval(room.getId(), "en").get("hasChanges"));

        amenityService.replace(room.getId(), Map.of("AIR_CONDITIONING", "ONE_ROOM"));
        Map<String, Object> diff = amenityService.changesSinceApproval(room.getId(), "en");
        assertEquals(1, ((List<?>) diff.get("added")).size());
        assertEquals(1, ((List<?>) diff.get("removed")).size());
    }

    @Test
    void deletingTheListingDeletesItsAmenitiesAndPairsAreUnique() {
        Room room = listing("Gyumri", PropertyKind.HOUSE, "House", "50", 40.79, 43.85);
        amenityService.replace(room.getId(), Map.of("TONIR", ""));
        amenityService.snapshotApproved(room.getId());
        assertThrows(Exception.class, () -> jdbc.update(
                "INSERT INTO room_amenities (room_id, code) VALUES (?, 'TONIR')", room.getId()));

        roomRepository.deleteById(room.getId());

        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM room_amenities WHERE room_id = ?", Integer.class, room.getId()));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM room_amenities_approved WHERE room_id = ?", Integer.class, room.getId()));
    }

    @Test
    void manyListingsLoadInOneQuery() {
        Room a = listing("Yerevan", PropertyKind.HOTEL, "Standard", "60", 40.18, 44.51);
        Room b = listing("Yerevan", PropertyKind.HOTEL, "Deluxe", "90", 40.18, 44.51);
        amenityService.replace(a.getId(), Map.of("WIFI", ""));
        Map<Long, List<AmenityDTO>> both = amenityService.forRooms(List.of(a.getId(), b.getId()));
        assertEquals(1, both.get(a.getId()).size());
        assertTrue(both.get(b.getId()).isEmpty());
    }
}
