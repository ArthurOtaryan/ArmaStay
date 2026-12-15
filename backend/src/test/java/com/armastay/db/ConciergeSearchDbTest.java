package com.armastay.db;

import com.armastay.amenities.AmenityService;
import com.armastay.dto.Response;
import com.armastay.dto.RoomDTO;
import com.armastay.dto.RoomSearchCriteria;
import com.armastay.entity.HonestyReportStatus;
import com.armastay.entity.ListingHonestyAspect;
import com.armastay.entity.ListingHonestyReport;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;
import com.armastay.honesty.ClaimStatus;
import com.armastay.honesty.HonestyAspect;
import com.armastay.honesty.HonestyReportService;
import com.armastay.repository.ListingHonestyAspectRepository;
import com.armastay.repository.ListingHonestyReportRepository;
import com.armastay.service.interfaces.IRoomService;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** CON-1: search filters on published honesty reports and on the price colour, on MySQL. */
@EnabledIfEnvironmentVariable(named = "IT_DB_URL", matches = ".+")
@TestPropertySource(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
class ConciergeSearchDbTest extends MySqlDbTestBase {

    private static final String TOWN = "Goris";

    @Autowired
    private IRoomService roomService;
    @Autowired
    private AmenityService amenityService;
    @Autowired
    private ListingHonestyReportRepository reports;
    @Autowired
    private ListingHonestyAspectRepository aspects;
    @Autowired
    private HonestyReportService honestyReportService;
    @Autowired
    private EntityManagerFactory entityManagerFactory;
    @Autowired
    private JdbcTemplate jdbc;

    private final List<Long> created = new ArrayList<>();

    /** Other classes share the database: these listings must not change their prices or counts. */
    @AfterEach
    void hideListings() {
        created.forEach(id -> jdbc.update("UPDATE rooms SET moderation_status = 'REJECTED' WHERE id = ?", id));
    }

    @Test
    void onlyAPublishedConfirmationPassesAndEveryAspectIsRequired() {
        Room both = house("60");
        Room quietOnly = house("61");
        Room draft = house("62");
        Room disputed = house("63");
        Room noisy = house("64");
        Room noReport = house("65");
        report(both, HonestyReportStatus.PUBLISHED, Map.of(HonestyAspect.NOISE, ClaimStatus.CONFIRMED, HonestyAspect.WIFI, ClaimStatus.CONFIRMED));
        report(quietOnly, HonestyReportStatus.PUBLISHED, Map.of(HonestyAspect.NOISE, ClaimStatus.CONFIRMED, HonestyAspect.WIFI, ClaimStatus.NO_DATA));
        report(draft, HonestyReportStatus.DRAFT_FOR_HOST, Map.of(HonestyAspect.NOISE, ClaimStatus.CONFIRMED));
        report(disputed, HonestyReportStatus.PUBLISHED, Map.of(HonestyAspect.NOISE, ClaimStatus.DISPUTED));
        report(noisy, HonestyReportStatus.PUBLISHED, Map.of(HonestyAspect.NOISE, ClaimStatus.CONTRADICTED));

        assertEquals(Set.of(both.getId(), quietOnly.getId()), mine(criteria(HonestyAspect.NOISE)));
        assertEquals(Set.of(both.getId()), mine(criteria(HonestyAspect.NOISE, HonestyAspect.WIFI)));
        assertFalse(mine(criteria(HonestyAspect.NOISE)).contains(noReport.getId()), "not confirmed is not the same as confirmed");

        Response counted = roomService.searchRooms(criteria(HonestyAspect.NOISE));
        assertEquals(counted.getRoomList().size(), counted.getTotalCount(), "the count uses the same subquery");
    }

    @Test
    void contradictedAmenityIsLeftOutOnlyWhenPublishedAndNotDismissed() {
        Room fine = house("70");
        Room flagged = house("71");
        Room draft = house("72");
        Room dismissed = house("73");
        for (Room room : List.of(fine, flagged, draft, dismissed)) {
            Map<String, String> ticks = new LinkedHashMap<>();
            ticks.put("AIR_CONDITIONING", "ALL_ROOMS");
            amenityService.replace(room.getId(), ticks);
        }
        report(flagged, HonestyReportStatus.PUBLISHED, Map.of(HonestyAspect.HEATING_COOLING, ClaimStatus.CONTRADICTED));
        report(draft, HonestyReportStatus.DRAFT_FOR_HOST, Map.of(HonestyAspect.HEATING_COOLING, ClaimStatus.CONTRADICTED));
        report(dismissed, HonestyReportStatus.PUBLISHED, Map.of(HonestyAspect.HEATING_COOLING, ClaimStatus.CONTRADICTED));
        aspects.save(new ListingHonestyAspect(dismissed.getId(), HonestyAspect.HEATING_COOLING, ClaimStatus.CONTRADICTED, 0, 3, false));

        RoomSearchCriteria all = criteria();
        all.setAmenities(new ArrayList<>(List.of("AIR_CONDITIONING")));
        assertEquals(Set.of(fine.getId(), flagged.getId(), draft.getId(), dismissed.getId()), mine(all));

        RoomSearchCriteria checked = criteria();
        checked.setAmenities(new ArrayList<>(List.of("AIR_CONDITIONING")));
        checked.setExcludeContradicted(true);
        assertEquals(Set.of(fine.getId(), draft.getId(), dismissed.getId()), mine(checked));

        RoomSearchCriteria nothingRequested = criteria();
        nothingRequested.setExcludeContradicted(true);
        assertTrue(mine(nothingRequested).contains(flagged.getId()), "only the requested aspect counts");
    }

    @Test
    void fairPriceKeepsGreenListingsWithCorrectCountAndPages() {
        List<Long> usual = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            usual.add(house("100").getId());
        }
        Room expensive = house("300");
        for (LocalDate[] dates : new LocalDate[][]{{null, null}, {LocalDate.now().plusDays(40), LocalDate.now().plusDays(43)}}) {
            RoomSearchCriteria first = fair(dates, 4, 0);
            Response page1 = roomService.searchRooms(first);
            Response page2 = roomService.searchRooms(fair(dates, 4, 1));
            assertEquals(200, page1.getStatusCode(), page1.getMessage());
            assertEquals(4, page1.getRoomList().size());
            assertEquals(page1.getTotalCount(), page2.getTotalCount());
            assertEquals(4, first.getLimit(), "the caller's page is put back");

            Set<Long> all = mine(fair(dates, 200, 0));
            assertTrue(all.containsAll(usual));
            assertFalse(all.contains(expensive.getId()));
            Set<Long> paged = ids(page1);
            paged.addAll(ids(page2));
            assertEquals(Math.min(8, page1.getTotalCount()), paged.size(), "pages do not overlap");
        }
    }

    @Test
    void trustFiltersUseAConstantNumberOfStatements() {
        for (int i = 0; i < 12; i++) {
            Room room = house(String.valueOf(90 + i));
            report(room, HonestyReportStatus.PUBLISHED, Map.of(HonestyAspect.NOISE, ClaimStatus.CONFIRMED));
        }
        long small = statementsFor(2);
        long large = statementsFor(10);
        assertEquals(small, large, "SQL statements do not grow with the number of cards");
        assertTrue(large <= 10, "constant number of statements, got " + large);
    }

    @Test
    void savingAReportRewritesItsRowsAndTheyGoWithIt() {
        Room room = house("80");
        amenityService.replace(room.getId(), new LinkedHashMap<>(Map.of("WIFI", "100")));
        honestyReportService.reaggregate(room.getId());
        List<ListingHonestyAspect> rows = aspects.findByRoomId(room.getId());
        assertEquals(1, rows.size());
        assertEquals(HonestyAspect.WIFI, rows.get(0).getAspect());
        assertEquals(ClaimStatus.NO_DATA, rows.get(0).getStatus());

        amenityService.replace(room.getId(), new LinkedHashMap<>(Map.of("PARKING", "FREE")));
        honestyReportService.reaggregate(room.getId());
        honestyReportService.reaggregate(room.getId());
        assertEquals(List.of(HonestyAspect.PARKING), aspects.findByRoomId(room.getId()).stream().map(ListingHonestyAspect::getAspect).toList());

        reports.deleteById(room.getId());
        assertTrue(aspects.findByRoomId(room.getId()).isEmpty());
    }

    /** The INSERT … JSON_TABLE of V38, on a report stored before it. */
    @Test
    void migrationBackfillReadsStoredReports() throws Exception {
        Room room = house("81");
        ListingHonestyReport report = entity(room, HonestyReportStatus.PUBLISHED);
        report.setReportJson("{\"claims\":[{\"aspect\":\"NOISE\",\"status\":\"CONTRADICTED\",\"supporting\":1,"
                + "\"contradicting\":3,\"visibleToGuests\":true},{\"aspect\":\"WIFI\",\"status\":\"CONFIRMED\","
                + "\"supporting\":2,\"contradicting\":0,\"visibleToGuests\":false}]}");
        reports.saveAndFlush(report);
        Room broken = house("82");
        ListingHonestyReport unreadable = entity(broken, HonestyReportStatus.PUBLISHED);
        unreadable.setReportJson("not json");
        reports.saveAndFlush(unreadable);

        String migration = new String(getClass().getResourceAsStream("/db/migration/V38__honesty_aspects.sql").readAllBytes(),
                java.nio.charset.StandardCharsets.UTF_8);
        String insert = migration.substring(migration.indexOf("INSERT IGNORE")).trim();
        jdbc.update(insert.substring(0, insert.length() - 1));

        Map<HonestyAspect, ListingHonestyAspect> rows = aspects.findByRoomId(room.getId()).stream()
                .collect(Collectors.toMap(ListingHonestyAspect::getAspect, row -> row));
        assertEquals(2, rows.size());
        assertTrue(rows.get(HonestyAspect.NOISE).isGuestFlag());
        assertEquals(3, rows.get(HonestyAspect.NOISE).getContradicting());
        assertFalse(rows.get(HonestyAspect.WIFI).isGuestFlag());
        assertTrue(aspects.findByRoomId(broken.getId()).isEmpty());
    }

    // ---------------------------------------------------------------- helpers

    private Room house(String price) {
        Room room = listing(TOWN, PropertyKind.HOUSE, "House", price, 39.5111, 46.3417);
        created.add(room.getId());
        return room;
    }

    private static ListingHonestyReport entity(Room room, HonestyReportStatus status) {
        ListingHonestyReport report = new ListingHonestyReport();
        report.setRoomId(room.getId());
        report.setReportJson("{}");
        report.setStatus(status);
        report.setGeneratedAt(LocalDateTime.now());
        return report;
    }

    private void report(Room room, HonestyReportStatus status, Map<HonestyAspect, ClaimStatus> statuses) {
        reports.saveAndFlush(entity(room, status));
        statuses.forEach((aspect, value) -> aspects.save(new ListingHonestyAspect(room.getId(), aspect, value,
                value == ClaimStatus.CONFIRMED ? 3 : 0, value == ClaimStatus.CONTRADICTED ? 3 : 0, value == ClaimStatus.CONTRADICTED)));
    }

    private static RoomSearchCriteria criteria(HonestyAspect... confirmed) {
        RoomSearchCriteria criteria = new RoomSearchCriteria();
        criteria.setCity(TOWN);
        criteria.setLimit(200);
        criteria.setConfirmedAspects(List.of(confirmed));
        return criteria;
    }

    private static RoomSearchCriteria fair(LocalDate[] dates, int limit, int page) {
        RoomSearchCriteria criteria = criteria();
        criteria.setFairPriceOnly(true);
        criteria.setCheckInDate(dates[0]);
        criteria.setCheckOutDate(dates[1]);
        criteria.setLimit(limit);
        criteria.setPage(page);
        return criteria;
    }

    /** Matches among the listings of this test only. */
    private Set<Long> mine(RoomSearchCriteria criteria) {
        Response response = roomService.searchRooms(criteria);
        assertEquals(200, response.getStatusCode(), response.getMessage());
        Set<Long> found = ids(response);
        found.retainAll(created);
        return found;
    }

    private static Set<Long> ids(Response response) {
        return response.getRoomList().stream().map(RoomDTO::getId).collect(Collectors.toSet());
    }

    private long statementsFor(int limit) {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        RoomSearchCriteria criteria = criteria(HonestyAspect.NOISE);
        criteria.setFairPriceOnly(true);
        criteria.setExcludeContradicted(true);
        criteria.setLimit(limit);
        statistics.clear();
        Response response = roomService.searchRooms(criteria);
        assertEquals(200, response.getStatusCode(), response.getMessage());
        assertEquals(limit, response.getRoomList().size());
        return statistics.getPrepareStatementCount();
    }
}
