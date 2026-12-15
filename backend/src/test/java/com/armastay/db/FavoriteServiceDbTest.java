package com.armastay.db;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.controller.RoomController;
import com.armastay.dto.FavoriteDTO;
import com.armastay.dto.Response;
import com.armastay.dto.RoomDTO;
import com.armastay.entity.HonestyReportStatus;
import com.armastay.entity.ListingHonestyAspect;
import com.armastay.entity.ListingHonestyReport;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.entity.User;
import com.armastay.honesty.ClaimStatus;
import com.armastay.honesty.HonestyAspect;
import com.armastay.repository.FavoriteRepository;
import com.armastay.repository.ListingHonestyAspectRepository;
import com.armastay.repository.ListingHonestyReportRepository;
import com.armastay.service.interfaces.IFavoriteService;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** FAV-2, FAV-3 on MySQL: repeats and races, other people's favorites, unavailable listings, changes, no N+1. */
@EnabledIfEnvironmentVariable(named = "IT_DB_URL", matches = ".+")
@TestPropertySource(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
class FavoriteServiceDbTest extends MySqlDbTestBase {

    private static final String TOWN = "Ashtarak";

    @Autowired
    private IFavoriteService service;
    @Autowired
    private FavoriteRepository favorites;
    @Autowired
    private ListingHonestyReportRepository reports;
    @Autowired
    private ListingHonestyAspectRepository aspects;
    @Autowired
    private RoomController roomController;
    @Autowired
    private EntityManagerFactory entityManagerFactory;
    @Autowired
    private ObjectMapper mapper;
    @Autowired
    private JdbcTemplate jdbc;

    private final List<Long> created = new ArrayList<>();

    @AfterEach
    void clean() {
        SecurityContextHolder.clearContext();
        created.forEach(id -> jdbc.update("UPDATE rooms SET moderation_status = 'REJECTED' WHERE id = ?", id));
    }

    private Room house(String price) {
        Room room = listing(TOWN, PropertyKind.HOUSE, "House", price, 40.30, 44.36);
        created.add(room.getId());
        return room;
    }

    private void report(Room room, HonestyReportStatus status, HonestyAspect aspect, ClaimStatus claim, int supporting, int contradicting) {
        ListingHonestyReport report = reports.findById(room.getId()).orElseGet(ListingHonestyReport::new);
        report.setRoomId(room.getId());
        report.setReportJson("{}");
        report.setStatus(status);
        report.setHonestyIndex(70);
        report.setGeneratedAt(LocalDateTime.now());
        reports.saveAndFlush(report);
        aspects.save(new ListingHonestyAspect(room.getId(), aspect, claim, supporting, contradicting, claim == ClaimStatus.CONTRADICTED));
    }

    private static void signIn(User user) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user.getEmail(), null, List.of()));
    }

    @Test
    void addingTwiceKeepsOneRowAndTheFirstSnapshot() {
        User guest = guest("fav");
        Room room = house("60");
        assertEquals(200, service.add(guest, room.getId()).getStatusCode());
        jdbc.update("UPDATE rooms SET room_price = 45 WHERE id = ?", room.getId());
        assertEquals(200, service.add(guest, room.getId()).getStatusCode());
        assertEquals(1, favorites.countByUserId(guest.getId()));
        assertEquals(new BigDecimal("15.00"), service.cards(guest, "en").get(0).getPriceDrop());

        assertEquals(200, service.remove(guest, room.getId()).getStatusCode());
        assertEquals(200, service.remove(guest, room.getId()).getStatusCode(), "removing again is not an error");
        assertEquals(0, favorites.countByUserId(guest.getId()));
    }

    @Test
    void manyClicksAtOnceGiveOneRowAndNoError() throws Exception {
        User guest = guest("fav");
        Room room = house("60");
        int clicks = 8;
        ExecutorService pool = Executors.newFixedThreadPool(clicks);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> answers = new ArrayList<>();
        for (int i = 0; i < clicks; i++) {
            answers.add(pool.submit(() -> {
                start.await();
                return service.add(guest, room.getId()).getStatusCode();
            }));
        }
        start.countDown();
        for (Future<Integer> answer : answers) {
            assertEquals(200, answer.get());
        }
        pool.shutdown();
        assertEquals(1, favorites.countByUserId(guest.getId()));
    }

    @Test
    void otherPeoplesFavoritesAreOutOfReach() {
        User owner = guest("fav-owner");
        User stranger = guest("fav-stranger");
        Room room = house("60");
        service.add(owner, room.getId());
        Long entry = service.cards(owner, "en").get(0).getId();
        assertEquals(200, service.updateNote(owner, room.getId(), "  для поездки летом\n с семьёй ").getStatusCode());

        assertTrue(service.cards(stranger, "en").isEmpty());
        assertEquals(404, service.removeEntry(stranger, entry).getStatusCode());
        assertEquals(404, service.updateNote(stranger, room.getId(), "hi").getStatusCode());
        service.remove(stranger, room.getId());
        assertEquals("для поездки летом с семьёй", service.cards(owner, "en").get(0).getNote());

        assertEquals(400, service.updateNote(owner, room.getId(), "x".repeat(201)).getStatusCode());
        assertEquals(200, service.updateNote(owner, room.getId(), "x".repeat(200)).getStatusCode());
        assertEquals(200, service.updateNote(owner, room.getId(), "  ").getStatusCode());
        assertNull(service.cards(owner, "en").get(0).getNote());
    }

    @Test
    void anUnavailableListingStaysWithItsSnapshotOnly() {
        User guest = guest("fav");
        Room pending = house("60");
        Room deleted = house("70");
        service.add(guest, pending.getId());
        service.add(guest, deleted.getId());
        String title = pending.getHotelName();
        jdbc.update("UPDATE rooms SET moderation_status = 'PENDING', hotel_name = 'Unmoderated text', room_price = 5 WHERE id = ?", pending.getId());
        jdbc.update("DELETE FROM rooms WHERE id = ?", deleted.getId());

        List<FavoriteDTO> cards = service.cards(guest, "ru");
        assertEquals(2, cards.size());
        for (FavoriteDTO card : cards) {
            assertFalse(card.isAvailable());
            assertNull(card.getPrice());
            assertNull(card.getPriceDrop());
            assertNull(card.getChanges());
        }
        FavoriteDTO hidden = cards.stream().filter(card -> card.getRoomId() != null).findFirst().orElseThrow();
        assertEquals(title, hidden.getTitle(), "edits nobody has approved are not shown");
        FavoriteDTO gone = cards.stream().filter(card -> card.getRoomId() == null).findFirst().orElseThrow();
        assertEquals(TOWN, gone.getCity());
        assertEquals(200, service.removeEntry(guest, gone.getId()).getStatusCode());

        assertEquals(404, service.add(guest("fav"), pending.getId()).getStatusCode(), "cannot save what guests cannot see");
        assertEquals(404, service.add(guest, 999_999_999L).getStatusCode());
        assertEquals(200, service.add(guest, pending.getId()).getStatusCode(), "a repeat of a saved one is still fine");
    }

    @Test
    void honestyNewsComeOnlyFromAPublishedReport() {
        User guest = guest("fav");
        Room room = house("60");
        report(room, HonestyReportStatus.PUBLISHED, HonestyAspect.WIFI, ClaimStatus.NO_DATA, 1, 0);
        service.add(guest, room.getId());
        assertEquals(70, service.cards(guest, "ru").get(0).getSavedHonestyIndex());
        assertTrue(service.cards(guest, "ru").get(0).getChanges().isEmpty());

        report(room, HonestyReportStatus.DRAFT_FOR_HOST, HonestyAspect.NOISE, ClaimStatus.CONTRADICTED, 1, 3);
        assertTrue(service.cards(guest, "ru").get(0).getChanges().isEmpty(), "a draft for the host is not shown");
        assertNull(service.cards(guest, "ru").get(0).getHonestyIndex());

        report(room, HonestyReportStatus.PUBLISHED, HonestyAspect.WIFI, ClaimStatus.CONFIRMED, 3, 0);
        assertEquals(List.of("Появился флаг: гости пишут, что шумно", "Подтверждено гостями: Wi-Fi"),
                service.cards(guest, "ru").get(0).getChanges().stream().map(FavoriteDTO.Change::text).toList());
    }

    @Test
    void searchMarksFavoritesWithOneQueryAndVisitorsCostNone() throws Exception {
        User guest = guest("fav");
        Room saved = house("60");
        for (int i = 0; i < 10; i++) {
            house(String.valueOf(70 + i));
        }
        service.add(guest, saved.getId());
        service.add(guest("fav-other"), created.get(3));

        long visitor = searchStatements(10, null);
        signIn(guest);
        assertEquals(visitor + 1, searchStatements(10, null), "exactly one query more for a signed-in guest");
        assertEquals(searchStatements(2, null), searchStatements(10, null), "independent of the number of cards");

        List<RoomDTO> marked = new ArrayList<>();
        searchStatements(200, marked);
        for (RoomDTO room : marked) {
            assertEquals(room.getId().equals(saved.getId()), room.getFavorite(), "only this guest's own hearts");
        }
        JsonNode json = mapper.valueToTree(marked.get(0));
        assertTrue(json.has("isFavorite") && !json.has("favorite"), json.toString());
        Response byId = roomController.getRoomById(saved.getId()).getBody();
        assertEquals(Boolean.TRUE, byId.getRoom().getFavorite());
        SecurityContextHolder.clearContext();
        assertEquals(Boolean.FALSE, roomController.getRoomById(saved.getId()).getBody().getRoom().getFavorite());
    }

    private long searchStatements(int limit, List<RoomDTO> into) {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        Response response = roomController.searchRooms(TOWN, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, false, false, null, null, null, null, limit, null).getBody();
        assertEquals(200, response.getStatusCode(), response.getMessage());
        if (into != null) {
            into.addAll(response.getRoomList());
        } else {
            assertEquals(limit, response.getRoomList().size());
        }
        return statistics.getPrepareStatementCount();
    }

    @Test
    void theListUsesAConstantNumberOfQueries() {
        User few = guest("fav-few");
        User many = guest("fav-many");
        for (int i = 0; i < 12; i++) {
            Room room = house(String.valueOf(50 + i));
            report(room, HonestyReportStatus.PUBLISHED, HonestyAspect.WIFI, ClaimStatus.CONFIRMED, 2, 0);
            service.add(many, room.getId());
            if (i < 2) {
                service.add(few, room.getId());
            }
        }
        long small = listStatements(few, 2);
        long large = listStatements(many, 12);
        assertEquals(small, large);
        assertTrue(large <= 5, "constant number of queries, got " + large);
    }

    private long listStatements(User user, int expected) {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        assertEquals(expected, service.cards(user, "en").size());
        return statistics.getPrepareStatementCount();
    }
}
