package com.armastay.db;

import com.armastay.amenities.AmenityService;
import com.armastay.dto.Response;
import com.armastay.dto.RoomDTO;
import com.armastay.dto.RoomSearchCriteria;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;
import com.armastay.service.interfaces.IRoomService;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** AMN-4: amenity filters on MySQL — AND logic in one subquery, and no N+1 when cards carry their amenities. */
@EnabledIfEnvironmentVariable(named = "IT_DB_URL", matches = ".+")
@TestPropertySource(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
class AmenitySearchDbTest extends MySqlDbTestBase {

    @Autowired
    private IRoomService roomService;

    @Autowired
    private AmenityService amenityService;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private Room both;
    private Room wifiOnly;
    private Room parkingOnly;

    @BeforeEach
    void listings() {
        // A town of its own so rows from other tests never mix in.
        both = listing("Ijevan", PropertyKind.HOUSE, "House", "70", 40.8756, 45.1492);
        wifiOnly = listing("Ijevan", PropertyKind.HOUSE, "House", "60", 40.8756, 45.1492);
        parkingOnly = listing("Ijevan", PropertyKind.HOTEL, "Standard", "50", 40.8756, 45.1492);
        amenityService.replace(both.getId(), ticks("WIFI", "100", "PARKING", "FREE", "AIR_CONDITIONING", "ALL_ROOMS"));
        amenityService.replace(wifiOnly.getId(), ticks("WIFI", null));
        amenityService.replace(parkingOnly.getId(), ticks("PARKING", "PAID"));
    }

    @Test
    void severalAmenitiesMeanAnd() {
        Set<Long> wifiAndParking = ids(search(List.of("WIFI", "PARKING")));
        assertTrue(wifiAndParking.contains(both.getId()));
        assertFalse(wifiAndParking.contains(wifiOnly.getId()));
        assertFalse(wifiAndParking.contains(parkingOnly.getId()));

        Set<Long> parking = ids(search(List.of("parking")));
        assertTrue(parking.containsAll(Set.of(both.getId(), parkingOnly.getId())));
        assertFalse(parking.contains(wifiOnly.getId()));

        Response response = search(List.of("WIFI", "PARKING"));
        assertEquals(response.getRoomList().size(), response.getTotalCount(), "the count uses the same subquery");
        RoomDTO card = response.getRoomList().stream().filter(room -> room.getId().equals(both.getId())).findFirst().orElseThrow();
        assertEquals(List.of("WIFI", "AIR_CONDITIONING", "PARKING"),
                card.getAmenities().stream().map(com.armastay.dto.AmenityDTO::getCode).toList());
    }

    @Test
    void repeatedCodesAndNoFilterBehave() {
        assertTrue(ids(search(List.of("WIFI", "wifi"))).containsAll(Set.of(both.getId(), wifiOnly.getId())));
        assertEquals(3, ids(search(null)).stream().filter(id -> Set.of(both.getId(), wifiOnly.getId(), parkingOnly.getId()).contains(id)).count());
        assertTrue(ids(search(List.of("WIFI", "TONIR"))).isEmpty());
    }

    @Test
    void unknownAmenityIs400() {
        RoomSearchCriteria criteria = criteria(List.of("HELIPAD"));
        assertEquals(400, roomService.searchRooms(criteria).getStatusCode());
    }

    @Test
    void cardsLoadAmenitiesWithoutNPlusOne() {
        for (int i = 0; i < 8; i++) {
            Room extra = listing("Ijevan", PropertyKind.HOUSE, "House", String.valueOf(80 + i), 40.8756, 45.1492);
            amenityService.replace(extra.getId(), ticks("WIFI", null, "KITCHEN", null));
        }
        long small = statementsFor(2);
        long large = statementsFor(10);
        assertEquals(small, large, "SQL statements do not grow with the number of cards");
        // search, count, ratings of the page, amenities of the page, plus the validator's own lookups: a constant.
        assertTrue(large <= 8, "constant number of statements, got " + large);
    }

    private long statementsFor(int limit) {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        RoomSearchCriteria criteria = criteria(List.of("WIFI"));
        criteria.setLimit(limit);
        Response response = roomService.searchRooms(criteria);
        assertEquals(200, response.getStatusCode(), response.getMessage());
        assertEquals(limit, response.getRoomList().size());
        assertTrue(response.getRoomList().stream().allMatch(room -> room.getAmenities() != null && !room.getAmenities().isEmpty()));
        return statistics.getPrepareStatementCount();
    }

    private Response search(List<String> amenities) {
        Response response = roomService.searchRooms(criteria(amenities));
        if (response.getStatusCode() != 200) {
            throw new AssertionError(response.getMessage());
        }
        return response;
    }

    private static RoomSearchCriteria criteria(List<String> amenities) {
        RoomSearchCriteria criteria = new RoomSearchCriteria();
        criteria.setCity("Ijevan");
        criteria.setLimit(200);
        criteria.setAmenities(amenities == null ? null : new ArrayList<>(amenities));
        return criteria;
    }

    private static Set<Long> ids(Response response) {
        return response.getRoomList().stream().map(RoomDTO::getId).collect(Collectors.toSet());
    }

    private static Map<String, String> ticks(String... codeDetail) {
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i < codeDetail.length; i += 2) {
            map.put(codeDetail[i], codeDetail[i + 1]);
        }
        return map;
    }
}
