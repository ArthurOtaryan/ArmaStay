package com.armastay.db;

import com.armastay.entity.Favorite;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;
import com.armastay.entity.User;
import com.armastay.repository.FavoriteRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** FAV-1 on MySQL: one row per user and listing, what happens when either is deleted. */
@EnabledIfEnvironmentVariable(named = "IT_DB_URL", matches = ".+")
class FavoriteDbTest extends MySqlDbTestBase {

    @Autowired
    private FavoriteRepository favorites;
    @Autowired
    private JdbcTemplate jdbc;

    private Favorite favorite(User user, Room room) {
        Favorite favorite = new Favorite();
        favorite.setUserId(user.getId());
        favorite.setRoomId(room.getId());
        favorite.setCreatedAt(LocalDateTime.now());
        favorite.setSavedTitle(room.getHotelName());
        favorite.setSavedPrice(new BigDecimal("60.00"));
        favorite.setSavedHonestyIndex(80);
        favorite.setSavedAspects(Map.of("NOISE", "CONFIRMED", "WIFI", "FLAG"));
        return favorite;
    }

    private Room house() {
        return listing("Alaverdi", PropertyKind.HOUSE, "House", "60", 41.10, 44.66);
    }

    @Test
    void theSnapshotRoundTripsAndAPairIsUnique() {
        User guest = guest("fav");
        Room room = house();
        Long id = favorites.saveAndFlush(favorite(guest, room)).getId();
        Favorite stored = favorites.findById(id).orElseThrow();
        assertEquals(Map.of("NOISE", "CONFIRMED", "WIFI", "FLAG"), stored.getSavedAspects());
        assertEquals(80, stored.getSavedHonestyIndex());
        assertThrows(DataIntegrityViolationException.class, () -> favorites.saveAndFlush(favorite(guest, room)));
        User other = guest("fav-other");
        favorites.saveAndFlush(favorite(other, room));
        assertEquals(1, favorites.countByUserId(guest.getId()));
        assertEquals(Set.of(room.getId()), favorites.findSavedRoomIds(guest.getEmail(), List.of(room.getId(), 999_999_999L)));
        assertTrue(favorites.findByIdAndUserId(id, other.getId()).isEmpty(), "another person's entry is not found");
    }

    @Test
    void aDeletedListingKeepsTheCardAndADeletedUserTakesTheirFavorites() {
        User guest = guest("fav");
        Room first = house();
        Room second = house();
        Long firstId = favorites.saveAndFlush(favorite(guest, first)).getId();
        Long secondId = favorites.saveAndFlush(favorite(guest, second)).getId();
        jdbc.update("DELETE FROM rooms WHERE id IN (?, ?)", first.getId(), second.getId());
        assertNull(favorites.findById(firstId).orElseThrow().getRoomId());
        assertEquals(first.getHotelName(), favorites.findById(secondId).orElseThrow().getSavedTitle());
        assertEquals(2, favorites.countByUserId(guest.getId()), "several deleted listings do not collide");

        jdbc.update("DELETE FROM users WHERE id = ?", guest.getId());
        assertTrue(favorites.findById(firstId).isEmpty());
    }
}
