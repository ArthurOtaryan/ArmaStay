package com.armastay.config.seed;

import com.armastay.entity.Favorite;
import com.armastay.entity.Room;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.entity.User;
import com.armastay.favorites.FavoriteChanges;
import com.armastay.repository.FavoriteRepository;
import com.armastay.repository.ListingHonestyAspectRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * FAV-7 (dev profile only): five saved places of the demo guest, as if saved some days ago. Only the snapshots differ
 * from today's data — no listing, price or report is changed: one became 15 USD cheaper, one got an honesty flag, one
 * was confirmed as quiet, one has no news, one was deleted. Skipped when that guest already has any favorite, so a
 * restart never duplicates anything or brings back what was removed during a demo.
 */
@Component
@Profile("dev")
@Order(170)
public class DemoFavoritesSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoFavoritesSeeder.class);

    static final String GUEST = "seed.user05@armastay.local";
    static final BigDecimal DROP = new BigDecimal("15.00");
    /** Listings of the concierge demo (DemoConciergeSeeder). */
    static final String CHEAPER = "Demo: Maple Yard Studio";
    static final String FLAGGED = "Demo: Silent Night Flat";
    static final String CONFIRMED = "Demo: Opera Courtyard Flat";
    static final String DELETED = "Demo: Old Mill House";

    private final FavoriteRepository favoriteRepository;
    private final RoomRepository roomRepository;
    private final UserRepository userRepository;
    private final ListingHonestyAspectRepository aspectRepository;
    private final Clock clock;
    private final boolean enabled;

    public DemoFavoritesSeeder(FavoriteRepository favoriteRepository, RoomRepository roomRepository, UserRepository userRepository,
                               ListingHonestyAspectRepository aspectRepository, Clock clock,
                               @Value("${favorites.demo.enabled:false}") boolean enabled) {
        this.favoriteRepository = favoriteRepository;
        this.roomRepository = roomRepository;
        this.userRepository = userRepository;
        this.aspectRepository = aspectRepository;
        this.clock = clock;
        this.enabled = enabled;
    }

    @Override
    public void run(String... args) {
        if (!enabled) {
            return;
        }
        try {
            seed();
        } catch (RuntimeException exception) {
            // Demo data must never stop the application from starting.
            log.warn("Demo favorites skipped: {}", exception.getMessage());
        }
    }

    void seed() {
        Optional<User> guest = userRepository.findByEmail(GUEST);
        if (guest.isEmpty() || favoriteRepository.countByUserId(guest.get().getId()) > 0) {
            return;
        }
        Map<String, Room> demo = new HashMap<>();
        roomRepository.findByDemoTrueOrderByIdAsc().stream()
                .filter(room -> room.getModerationStatus() == RoomModerationStatus.APPROVED && room.getHotelName() != null)
                .forEach(room -> demo.putIfAbsent(room.getHotelName(), room));
        if (!demo.containsKey(CHEAPER) || !demo.containsKey(FLAGGED) || !demo.containsKey(CONFIRMED)) {
            log.info("Demo favorites skipped: the concierge demo listings are missing (DemoConciergeSeeder).");
            return;
        }
        List<Favorite> favorites = new ArrayList<>();
        Favorite cheaper = favorite(guest.get(), demo.get(CHEAPER), 18, "для поездки летом с семьёй");
        cheaper.setSavedPrice(cheaper.getSavedPrice().add(DROP));
        favorites.add(cheaper);
        Favorite flagged = favorite(guest.get(), demo.get(FLAGGED), 40, "рядом с концертным залом");
        flagged.setSavedAspects(Map.of("NOISE", "NO_DATA")); // before guests wrote about the noise
        favorites.add(flagged);
        Favorite confirmed = favorite(guest.get(), demo.get(CONFIRMED), 60, null);
        confirmed.setSavedAspects(Map.of("NOISE", "NO_DATA"));
        favorites.add(confirmed);
        roomRepository.findAll().stream()
                .filter(room -> !room.isDemo() && room.getModerationStatus() == RoomModerationStatus.APPROVED && room.getRoomPrice() != null)
                .filter(room -> "Dilijan".equalsIgnoreCase(room.getCity()))
                .min(java.util.Comparator.comparing(Room::getId))
                .ifPresent(room -> favorites.add(favorite(guest.get(), room, 5, "на выходные")));
        Favorite deleted = favorite(guest.get(), demo.get(CONFIRMED), 75, "спросить про завтрак");
        deleted.setRoomId(null);
        deleted.setSavedTitle(DELETED);
        deleted.setSavedCity("Goris");
        deleted.setSavedAspects(Map.of());
        favorites.add(deleted);
        favoriteRepository.saveAll(favorites);
        log.info("Demo favorites created for {}: {}", GUEST, favorites.size());
    }

    /** The same snapshot FavoriteService takes, dated {@code daysAgo} days ago. */
    private Favorite favorite(User guest, Room room, int daysAgo, String note) {
        Favorite favorite = new Favorite();
        favorite.setUserId(guest.getId());
        favorite.setRoomId(room.getId());
        favorite.setCreatedAt(LocalDateTime.now(clock).minusDays(daysAgo));
        favorite.setNote(note);
        favorite.setSavedTitle(room.getHotelName() == null ? room.getRoomType() : room.getHotelName());
        favorite.setSavedCity(room.getCity());
        favorite.setSavedPhotoUrl(room.getRoomPhotoUrl());
        favorite.setSavedPrice(room.getRoomPrice());
        favorite.setSavedAspects(FavoriteChanges.snapshot(aspectRepository.findPublishedByRoomIds(List.of(room.getId()))));
        return favorite;
    }
}
