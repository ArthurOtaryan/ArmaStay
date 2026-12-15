package com.armastay.db;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.ai.client.AiToolNames;
import com.armastay.ai.tools.AiToolExecutor;
import com.armastay.ai.tools.ChatUserContext;
import com.armastay.entity.Booking;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;
import com.armastay.entity.User;
import com.armastay.repository.BookingRepository;
import com.armastay.repository.FavoriteRepository;
import com.armastay.service.interfaces.IFavoriteService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** FAV-6 on MySQL: the real tool — only the chat's own user, the ordinary availability rules, read-only. */
@EnabledIfEnvironmentVariable(named = "IT_DB_URL", matches = ".+")
class FavoritesChatDbTest extends MySqlDbTestBase {

    @Autowired
    private AiToolExecutor tools;
    @Autowired
    private IFavoriteService favoriteService;
    @Autowired
    private FavoriteRepository favorites;
    @Autowired
    private BookingRepository bookings;
    @Autowired
    private ObjectMapper mapper;

    @AfterEach
    void clear() {
        ChatUserContext.clear();
    }

    private Room house(String name) {
        Room room = listing("Gavar", PropertyKind.HOUSE, "House", "60", 40.35, 45.12);
        room.setHotelName(name);
        return roomRepository.save(room);
    }

    private JsonNode call(Map<String, Object> arguments) throws Exception {
        return mapper.readTree(tools.executeAsJson(AiToolNames.LIST_MY_FAVORITES, mapper.writeValueAsString(arguments)));
    }

    private static List<String> titles(JsonNode root) {
        List<String> titles = new ArrayList<>();
        root.path("data").path("favorites").forEach(card -> titles.add(card.path("title").asText()));
        return titles;
    }

    @Test
    void onlyTheChatsOwnUserWhateverTheArgumentsSay() throws Exception {
        User owner = guest("chat-owner");
        User stranger = guest("chat-stranger");
        Room mine = house("Mine");
        Room theirs = house("Theirs");
        favoriteService.add(owner, mine.getId());
        favoriteService.updateNote(owner, mine.getId(), "a private note");
        favoriteService.add(stranger, theirs.getId());

        JsonNode outside = call(Map.of("email", owner.getEmail(), "userId", owner.getId()));
        assertFalse(outside.path("success").asBoolean(), "no chat, no data");
        assertEquals("FORBIDDEN_TOOL", outside.path("errorCode").asText());

        ChatUserContext.set(owner.getEmail());
        JsonNode own = call(Map.of("email", stranger.getEmail(), "userId", stranger.getId(), "user_id", stranger.getId()));
        assertEquals(List.of("Mine"), titles(own));
        assertFalse(own.toString().contains("a private note"), "notes never reach the history a model reads");
        assertFalse(own.toString().contains(owner.getEmail()));
        assertEquals(1, favorites.countByUserId(owner.getId()), "read-only");
    }

    @Test
    void datesUseTheOrdinaryAvailabilityRules() throws Exception {
        User user = guest("chat-dates");
        Room free = house("Free");
        Room booked = house("Booked");
        Room held = house("Held");
        Room expired = house("Expired hold");
        Room hidden = house("Hidden");
        for (Room room : List.of(free, booked, held, expired, hidden)) {
            favoriteService.add(user, room.getId());
        }
        LocalDate from = LocalDate.now().plusDays(60);
        book(booked, user, from.plusDays(1), from.plusDays(4), BookingStatus.CONFIRMED, Instant.now());
        book(free, user, from.minusDays(3), from, BookingStatus.CONFIRMED, Instant.now()); // leaves on the arrival day
        book(held, user, from, from.plusDays(2), BookingStatus.PENDING_PAYMENT, Instant.now());
        book(expired, user, from, from.plusDays(2), BookingStatus.PENDING_PAYMENT, Instant.now().minusSeconds(86_400));
        hidden.setModerationStatus(com.armastay.entity.RoomModerationStatus.PENDING);
        roomRepository.save(hidden);

        ChatUserContext.set(user.getEmail());
        JsonNode root = call(Map.of("checkInDate", from.toString(), "checkOutDate", from.plusDays(2).toString(), "lang", "ru"));
        assertTrue(root.path("success").asBoolean(), root.toString());
        Map<String, String> states = new TreeMap<>();
        root.path("data").path("favorites").forEach(card -> states.put(card.path("title").asText(),
                !card.path("available").asBoolean() ? "unavailable" : card.path("freeOnDates").asBoolean() ? "free" : "busy"));
        assertEquals(Map.of("Free", "free", "Booked", "busy", "Held", "busy", "Expired hold", "free", "Hidden", "unavailable"), states);

        for (Map<String, Object> bad : List.<Map<String, Object>>of(Map.of("checkInDate", from.toString()),
                Map.of("checkInDate", from.toString(), "checkOutDate", from.toString()),
                Map.of("checkInDate", "2020-01-01", "checkOutDate", "2020-01-03"),
                Map.of("checkInDate", "soon", "checkOutDate", "later"))) {
            assertFalse(call(bad).path("success").asBoolean(), bad.toString());
        }
    }

    private void book(Room room, User user, LocalDate from, LocalDate to, BookingStatus status, Instant createdAt) {
        Booking booking = new Booking();
        booking.setCheckInDate(from);
        booking.setCheckOutDate(to);
        booking.setNumOfAdults(1);
        booking.setStatus(status);
        booking.setCreatedAt(createdAt);
        booking.setBookingConfirmationCode(UUID.randomUUID().toString().substring(0, 12));
        booking.setRoom(room);
        booking.setUser(user);
        bookings.save(booking);
    }
}
