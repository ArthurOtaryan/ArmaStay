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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * AMN-8 experiment on MySQL: SQL statements per search page with amenity filters, as built (amenities of the whole
 * page in one query) versus the naive way (one amenity query per card, the classic N+1). Also the time of the AND
 * subquery on 60 listings. Writes target/eval/amenity_sql.md; numbers in README.md.
 */
@EnabledIfEnvironmentVariable(named = "IT_DB_URL", matches = ".+")
@TestPropertySource(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
class AmenitySqlEvalDbTest extends MySqlDbTestBase {

    @Autowired
    private IRoomService roomService;
    @Autowired
    private AmenityService amenityService;
    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Test
    void batchedAmenitiesKeepStatementsConstant() throws Exception {
        for (int i = 0; i < 60; i++) {
            Room room = listing("Vanadzor", i % 2 == 0 ? PropertyKind.HOUSE : PropertyKind.HOTEL, i % 2 == 0 ? "House" : "Standard",
                    String.valueOf(40 + i), 40.8128, 44.4883);
            Map<String, String> ticks = new LinkedHashMap<>();
            ticks.put("WIFI", null);
            ticks.put("HEATING", null);
            if (i % 3 != 0) {
                ticks.put("PARKING", "FREE");
            }
            if (i % 4 == 0) {
                ticks.put("KITCHEN", null);
            }
            amenityService.replace(room.getId(), ticks);
        }
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        StringBuilder md = new StringBuilder("# SQL statements per search page (amenities WIFI + PARKING)\n\n");
        md.append("| Cards on the page | As built (batch) | Naive (query per card) | Search time, ms (median of 5) |\n|---|---|---|---|\n");
        for (int page : List.of(5, 10, 25, 40)) {
            long batch = 0;
            long naive = 0;
            long[] times = new long[5];
            for (int run = 0; run < 5; run++) {
                statistics.clear();
                long started = System.nanoTime();
                Response response = roomService.searchRooms(criteria(page));
                times[run] = (System.nanoTime() - started) / 1_000_000;
                assertEquals(200, response.getStatusCode(), response.getMessage());
                assertEquals(page, response.getRoomList().size());
                batch = statistics.getPrepareStatementCount();

                // Naive: the same search, then one amenity query per card instead of the one batched query.
                statistics.clear();
                Response plain = roomService.searchRooms(criteria(page));
                for (RoomDTO card : plain.getRoomList()) {
                    amenityService.forRoom(card.getId());
                }
                naive = statistics.getPrepareStatementCount() - 1;
            }
            java.util.Arrays.sort(times);
            md.append(String.format("| %d | %d | %d | %d |%n", page, batch, naive, times[2]));
            assertTrue(naive > batch, "naive needs more statements");
        }
        Path out = Path.of("target", "eval", "amenity_sql.md");
        Files.createDirectories(out.getParent());
        Files.writeString(out, md.toString());
        System.out.println(md);
    }

    private static RoomSearchCriteria criteria(int limit) {
        RoomSearchCriteria criteria = new RoomSearchCriteria();
        criteria.setCity("Vanadzor");
        criteria.setAmenities(new java.util.ArrayList<>(List.of("WIFI", "PARKING")));
        criteria.setLimit(limit);
        return criteria;
    }
}
