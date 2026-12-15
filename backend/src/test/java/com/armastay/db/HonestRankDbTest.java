package com.armastay.db;

import com.armastay.dto.Response;
import com.armastay.dto.RoomDTO;
import com.armastay.dto.RoomSearchCriteria;
import com.armastay.dto.RoomSearchSortBy;
import com.armastay.entity.HonestyReportStatus;
import com.armastay.entity.ListingHonestyAspect;
import com.armastay.entity.ListingHonestyReport;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;
import com.armastay.honesty.ClaimStatus;
import com.armastay.honesty.HonestyAspect;
import com.armastay.repository.ListingHonestyAspectRepository;
import com.armastay.repository.ListingHonestyReportRepository;
import com.armastay.service.interfaces.IRoomService;
import com.armastay.service.search.HonestRank;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** PRD-1: the "Checked by guests" order in SQL is the HonestRank formula, and the badge reads published data only. */
@EnabledIfEnvironmentVariable(named = "IT_DB_URL", matches = ".+")
class HonestRankDbTest extends MySqlDbTestBase {

    private static final String TOWN = "Kapan";
    private static final double LAT = 39.2075;
    private static final double LON = 46.4058;

    @Autowired
    private IRoomService roomService;
    @Autowired
    private ListingHonestyReportRepository reports;
    @Autowired
    private ListingHonestyAspectRepository aspects;
    @Autowired
    private JdbcTemplate jdbc;

    private final List<Long> created = new ArrayList<>();
    private Room popular;
    private Room oneReview;
    private Room checked;
    private Room draft;
    private Room unrated;
    private Room bad;

    @BeforeEach
    void listings() {
        popular = house(4.6, 30);
        oneReview = house(5.0, 1);
        checked = house(4.4, 20);
        draft = house(4.4, 20);
        unrated = house(null, 0);
        bad = house(1.5, 20);
        report(checked, HonestyReportStatus.PUBLISHED, 90, 2);
        report(draft, HonestyReportStatus.DRAFT_FOR_HOST, 100, 3);
        report(bad, HonestyReportStatus.PUBLISHED, 85, 1);
    }

    @AfterEach
    void hide() {
        created.forEach(id -> jdbc.update("UPDATE rooms SET moderation_status = 'REJECTED' WHERE id = ?", id));
    }

    @Test
    void sqlOrderIsTheFormulaOnEveryPage() {
        List<Long> expected = expectedOrder();
        assertEquals(checked.getId(), expected.get(0));
        assertEquals(bad.getId(), expected.get(expected.size() - 1), "the bonus cannot lift a badly rated listing");
        assertEquals(expected, ids(search(criteria(200, 0))));

        List<Long> paged = new ArrayList<>();
        for (int page = 0; page < 3; page++) {
            paged.addAll(ids(search(criteria(2, page))));
        }
        assertEquals(expected, paged);
    }

    @Test
    void theRatingOrderIsTheBayesianAverage() {
        double average = townAverage();
        List<Long> expected = List.of(popular, oneReview, checked, draft, unrated, bad).stream()
                .sorted(Comparator.comparingDouble((Room room) -> HonestRank.rating(room.getAvgRating(), room.getReviewCount(), average))
                        .reversed().thenComparing(Comparator.comparingInt(Room::getReviewCount).reversed()).thenComparing(Room::getId))
                .map(Room::getId).toList();
        RoomSearchCriteria byRating = criteria(200, 0);
        byRating.setSortBy(RoomSearchSortBy.AVG_RATING);
        byRating.setSortDirection(org.springframework.data.domain.Sort.Direction.DESC);
        List<Long> found = ids(search(byRating));
        assertEquals(expected, found);
        assertEquals(popular.getId(), found.get(0), "one 5★ review does not beat thirty good ones");
        assertTrue(found.indexOf(unrated.getId()) < found.indexOf(bad.getId()), "no reviews is better than bad reviews");
        assertTrue(found.indexOf(unrated.getId()) > found.indexOf(checked.getId()), "and worse than good ones");
    }

    @Test
    void onlyAListingWithoutReviewsShowsItsTownsAverage() {
        Map<Long, RoomDTO> found = new HashMap<>();
        search(criteria(200, 0)).getRoomList().forEach(room -> found.put(room.getId(), room));
        assertEquals(Math.round(townAverage() * 10) / 10.0, found.get(unrated.getId()).getTownRating());
        assertEquals(null, found.get(unrated.getId()).getAvgRating(), "never shown as its own rating");
        assertEquals(0L, found.get(unrated.getId()).getReviewCount());
    }

    @Test
    void aTownWithoutReviewsShowsNoAverageAtAll() {
        Room lonely = listing("Stepanavan", PropertyKind.HOUSE, "House", "60", 41.01, 44.38);
        created.add(lonely.getId());
        jdbc.update("UPDATE rooms SET review_count = 0, avg_rating = NULL WHERE city = 'Stepanavan'");
        RoomSearchCriteria inTown = criteria(200, 0);
        inTown.setCity("Stepanavan");
        RoomDTO found = search(inTown).getRoomList().stream().filter(room -> room.getId().equals(lonely.getId())).findFirst().orElseThrow();
        assertEquals(null, found.getTownRating(), "the catalog's average is not this town's average");
    }

    private double townAverage() {
        return jdbc.queryForObject("SELECT SUM(avg_rating * review_count) / SUM(review_count) FROM rooms "
                + "WHERE city = ? AND review_count > 0 AND moderation_status = 'APPROVED'", Double.class, TOWN);
    }

    @Test
    void nearSearchUsesTheSameOrder() {
        RoomSearchCriteria near = criteria(200, 0);
        near.setCity(null);
        near.setNearCity(TOWN);
        near.setRadiusKm(5.0);
        assertEquals(expectedOrder(), ids(search(near)));
    }

    @Test
    void theBadgeNeedsAPublishedReport() {
        Map<Long, Boolean> badge = new HashMap<>();
        search(criteria(200, 0)).getRoomList().forEach(room -> badge.put(room.getId(), room.isGuestChecked()));
        assertTrue(badge.get(checked.getId()));
        assertFalse(badge.get(draft.getId()), "a draft is for the host only");
        assertFalse(badge.get(bad.getId()), "one confirmed promise is not enough");
        assertFalse(badge.get(unrated.getId()));
    }

    // ---------------------------------------------------------------- helpers

    private List<Long> expectedOrder() {
        double average = townAverage();
        Map<Long, Integer> published = Map.of(checked.getId(), 90, bad.getId(), 85);
        return List.of(popular, oneReview, checked, draft, unrated, bad).stream()
                .sorted(Comparator.comparingDouble((Room room) -> HonestRank.score(room.getAvgRating(), room.getReviewCount(),
                        average, published.get(room.getId()), 1.0)).reversed().thenComparing(Room::getId))
                .map(Room::getId).toList();
    }

    private Room house(Double rating, int count) {
        Room room = listing(TOWN, PropertyKind.HOUSE, "House", "60", LAT, LON);
        created.add(room.getId());
        jdbc.update("UPDATE rooms SET avg_rating = ?, review_count = ? WHERE id = ?", rating, count, room.getId());
        return roomRepository.findById(room.getId()).orElseThrow();
    }

    private void report(Room room, HonestyReportStatus status, int index, int confirmed) {
        ListingHonestyReport report = new ListingHonestyReport();
        report.setRoomId(room.getId());
        report.setHonestyIndex(index);
        report.setReportJson("{}");
        report.setStatus(status);
        report.setGeneratedAt(LocalDateTime.now());
        reports.saveAndFlush(report);
        HonestyAspect[] all = {HonestyAspect.NOISE, HonestyAspect.WIFI, HonestyAspect.PARKING};
        for (int i = 0; i < confirmed; i++) {
            aspects.save(new ListingHonestyAspect(room.getId(), all[i], ClaimStatus.CONFIRMED, 3, 0, false));
        }
    }

    private static RoomSearchCriteria criteria(int limit, int page) {
        RoomSearchCriteria criteria = new RoomSearchCriteria();
        criteria.setCity(TOWN);
        criteria.setSortBy(RoomSearchSortBy.GUEST_CHECKED);
        criteria.setLimit(limit);
        criteria.setPage(page);
        return criteria;
    }

    private Response search(RoomSearchCriteria criteria) {
        Response response = roomService.searchRooms(criteria);
        assertEquals(200, response.getStatusCode(), response.getMessage());
        return response;
    }

    private List<Long> ids(Response response) {
        return response.getRoomList().stream().map(RoomDTO::getId).filter(created::contains).toList();
    }
}
