package com.armastay.db;

import com.armastay.controller.RoomController;
import com.armastay.dto.Response;
import com.armastay.dto.RoomDTO;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;
import com.armastay.entity.User;
import com.armastay.repository.FavoriteRepository;
import com.armastay.repository.ListingHonestyAspectRepository;
import com.armastay.repository.ListingHonestyReportRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.service.interfaces.IFavoriteService;
import com.armastay.service.interfaces.IRoomService;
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

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * FAV-7 measurement on MySQL: SQL statements of a search page with isFavorite and of the favorites list, as built and
 * with a query per card. Writes target/eval/favorites_sql.md; numbers in README.md.
 */
@EnabledIfEnvironmentVariable(named = "IT_DB_URL", matches = ".+")
@TestPropertySource(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
class FavoriteSqlEvalDbTest extends MySqlDbTestBase {

    private static final String TOWN = "Jermuk";

    @Autowired
    private RoomController roomController;
    @Autowired
    private IRoomService roomService;
    @Autowired
    private IFavoriteService favoriteService;
    @Autowired
    private FavoriteRepository favorites;
    @Autowired
    private RoomRepository rooms;
    @Autowired
    private ListingHonestyAspectRepository aspects;
    @Autowired
    private ListingHonestyReportRepository reports;
    @Autowired
    private EntityManagerFactory entityManagerFactory;
    @Autowired
    private JdbcTemplate jdbc;

    private final List<Long> created = new ArrayList<>();

    @AfterEach
    void clean() {
        SecurityContextHolder.clearContext();
        created.forEach(id -> jdbc.update("UPDATE rooms SET moderation_status = 'REJECTED' WHERE id = ?", id));
    }

    @Test
    void statementsDoNotGrowWithTheNumberOfCards() throws Exception {
        for (int i = 0; i < 40; i++) {
            Room room = listing(TOWN, PropertyKind.HOUSE, "House", String.valueOf(40 + i), 39.84, 45.67);
            created.add(room.getId());
        }
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        StringBuilder md = new StringBuilder("| Cards | Search: visitor | Search: signed in, as built | Search: query per card "
                + "| Favorites list, as built | Favorites list: queries per card |\n|---|---|---|---|---|---|\n");
        List<Long> batches = new ArrayList<>();
        for (int cards : List.of(5, 10, 25, 40)) {
            User user = guest("fav-eval-" + cards);
            created.subList(0, cards).forEach(id -> favoriteService.add(user, id));

            SecurityContextHolder.clearContext();
            long visitor = search(statistics, cards);
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(user.getEmail(), null, List.of()));
            long batch = search(statistics, cards);

            statistics.clear();
            Response plain = roomService.searchRooms(criteria(cards));
            for (RoomDTO card : plain.getRoomList()) {
                favorites.findSavedRoomIds(user.getEmail(), List.of(card.getId()));
            }
            long searchNaive = statistics.getPrepareStatementCount();

            statistics.clear();
            assertEquals(cards, favoriteService.cards(user, "en").size());
            long list = statistics.getPrepareStatementCount();
            // Naive list: the favorites, then the listing, its honesty rows and its report for each card.
            statistics.clear();
            favorites.findByUserIdOrderByCreatedAtDescIdDesc(user.getId()).forEach(favorite -> {
                rooms.findApprovedByIds(List.of(favorite.getRoomId()));
                aspects.findPublishedByRoomIds(List.of(favorite.getRoomId()));
                reports.findById(favorite.getRoomId());
            });
            long listNaive = statistics.getPrepareStatementCount();

            assertEquals(visitor + 1, batch);
            assertTrue(searchNaive > batch && listNaive > list);
            batches.add(batch * 1000 + list);
            md.append("| %d | %d | %d | %d | %d | %d |%n".formatted(cards, visitor, batch, searchNaive, list, listNaive));
        }
        assertEquals(1, batches.stream().distinct().count(), "constant for every size: " + md);
        Path out = Path.of("target", "eval", "favorites_sql.md");
        Files.createDirectories(out.getParent());
        Files.writeString(out, md.toString());
    }

    private static com.armastay.dto.RoomSearchCriteria criteria(int limit) {
        com.armastay.dto.RoomSearchCriteria criteria = new com.armastay.dto.RoomSearchCriteria();
        criteria.setCity(TOWN);
        criteria.setLimit(limit);
        return criteria;
    }

    private long search(Statistics statistics, int limit) {
        statistics.clear();
        Response response = roomController.searchRooms(TOWN, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, false, false, null, null, null, null, limit, null).getBody();
        assertEquals(limit, response.getRoomList().size());
        return statistics.getPrepareStatementCount();
    }
}
