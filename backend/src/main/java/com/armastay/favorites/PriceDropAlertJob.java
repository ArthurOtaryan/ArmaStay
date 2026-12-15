package com.armastay.favorites;

import com.armastay.entity.Favorite;
import com.armastay.entity.Room;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.entity.User;
import com.armastay.repository.FavoriteRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.repository.UserRepository;
import com.armastay.service.EmailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Once a day: guests whose saved listings became cheaper get one email with every drop (unlike a price shown only
 * when the guest happens to open the favorites page). A drop is announced once; only a further drop is announced
 * again. Hidden, rejected or deleted listings are never announced.
 */
@Component
public class PriceDropAlertJob {

    private static final Logger log = LoggerFactory.getLogger(PriceDropAlertJob.class);

    private final FavoriteRepository favorites;
    private final RoomRepository rooms;
    private final UserRepository users;
    private final EmailService email;
    private final boolean enabled;
    private final String favoritesUrl;

    public PriceDropAlertJob(FavoriteRepository favorites, RoomRepository rooms, UserRepository users, EmailService email,
                             @Value("${favorites.price-alerts.enabled:true}") boolean enabled,
                             @Value("${app.frontend-url:http://localhost:7071}") String frontendUrl) {
        this.favorites = favorites;
        this.rooms = rooms;
        this.users = users;
        this.email = email;
        this.enabled = enabled;
        this.favoritesUrl = frontendUrl.replaceAll("/+$", "") + "/profile#favorites";
    }

    /** The drop to announce, or null: below the saved price and below the last announced one. */
    public static BigDecimal announceableDrop(BigDecimal saved, BigDecimal alerted, BigDecimal current) {
        if (saved == null || current == null || current.signum() <= 0 || current.compareTo(saved) >= 0) {
            return null;
        }
        if (alerted != null && current.compareTo(alerted) >= 0) {
            return null;
        }
        return saved.subtract(current).setScale(2, RoundingMode.HALF_UP);
    }

    static String line(String title, BigDecimal saved, BigDecimal current, BigDecimal drop) {
        long pct = saved.signum() == 0 ? 0 : drop.multiply(BigDecimal.valueOf(100)).divide(saved, 0, RoundingMode.HALF_UP).longValue();
        return String.format("%s: %s → %s USD за ночь (−%s USD, −%d%%)", title, plain(saved), plain(current), plain(drop), pct);
    }

    private static String plain(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    @Scheduled(cron = "${favorites.price-alerts.cron:0 0 10 * * *}", zone = "Asia/Yerevan")
    @Transactional
    public void run() {
        if (enabled) {
            int sent = sendAlerts();
            if (sent > 0) {
                log.info("Price-drop alerts sent to {} guest(s)", sent);
            }
        }
    }

    /** @return how many guests were written to */
    @Transactional
    public int sendAlerts() {
        List<Favorite> saved = favorites.findByRoomIdIsNotNullAndSavedPriceIsNotNull();
        if (saved.isEmpty()) {
            return 0;
        }
        Map<Long, Room> roomById = rooms.findAllById(saved.stream().map(Favorite::getRoomId).distinct().toList()).stream()
                .collect(Collectors.toMap(Room::getId, Function.identity()));
        Map<Long, List<String>> linesByUser = new LinkedHashMap<>();
        List<Favorite> announced = new ArrayList<>();
        for (Favorite favorite : saved) {
            Room room = roomById.get(favorite.getRoomId());
            if (room == null || room.getModerationStatus() != RoomModerationStatus.APPROVED) {
                continue;
            }
            BigDecimal drop = announceableDrop(favorite.getSavedPrice(), favorite.getAlertedPrice(), room.getRoomPrice());
            if (drop == null) {
                continue;
            }
            String title = favorite.getSavedTitle() != null ? favorite.getSavedTitle() : "Объявление №" + room.getId();
            linesByUser.computeIfAbsent(favorite.getUserId(), id -> new ArrayList<>())
                    .add(line(title, favorite.getSavedPrice(), room.getRoomPrice(), drop));
            favorite.setAlertedPrice(room.getRoomPrice());
            announced.add(favorite);
        }
        if (linesByUser.isEmpty()) {
            return 0;
        }
        Map<Long, User> userById = users.findAllById(linesByUser.keySet()).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        linesByUser.forEach((userId, lines) -> {
            User user = userById.get(userId);
            if (user != null) {
                email.sendPriceDropNotice(user, lines, favoritesUrl);
            }
        });
        favorites.saveAll(announced);
        return (int) linesByUser.keySet().stream().filter(userById::containsKey).count();
    }
}
