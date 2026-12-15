package com.armastay.favorites;

import com.armastay.entity.Favorite;
import com.armastay.entity.Room;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.entity.User;
import com.armastay.repository.FavoriteRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.repository.UserRepository;
import com.armastay.service.EmailService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PriceDropAlertJobTest {

    private static BigDecimal usd(String value) {
        return new BigDecimal(value);
    }

    @Test
    void announcesOnlyNewDrops() {
        assertEquals(usd("20.00"), PriceDropAlertJob.announceableDrop(usd("100"), null, usd("80")));
        assertNull(PriceDropAlertJob.announceableDrop(usd("100"), null, usd("100")));
        assertNull(PriceDropAlertJob.announceableDrop(usd("100"), null, usd("120")));
        assertNull(PriceDropAlertJob.announceableDrop(usd("100"), usd("80"), usd("80")));
        assertEquals(usd("30.00"), PriceDropAlertJob.announceableDrop(usd("100"), usd("80"), usd("70")));
        assertNull(PriceDropAlertJob.announceableDrop(null, null, usd("70")));
    }

    @Test
    void lineShowsOldNewAndPercent() {
        assertEquals("Дом у Севана: 100 → 80 USD за ночь (−20 USD, −20%)",
                PriceDropAlertJob.line("Дом у Севана", usd("100"), usd("80"), usd("20")));
    }

    @Test
    void writesOncePerGuestAndRemembersPrice() {
        FavoriteRepository favorites = mock(FavoriteRepository.class);
        RoomRepository rooms = mock(RoomRepository.class);
        UserRepository users = mock(UserRepository.class);
        EmailService email = mock(EmailService.class);

        Favorite cheaper = favorite(1L, 10L, "100");
        Favorite hidden = favorite(1L, 11L, "100");
        when(favorites.findByRoomIdIsNotNullAndSavedPriceIsNotNull()).thenReturn(List.of(cheaper, hidden));
        when(rooms.findAllById(any())).thenReturn(List.of(
                room(10L, "75", RoomModerationStatus.APPROVED),
                room(11L, "50", RoomModerationStatus.PENDING)));
        User guest = new User();
        guest.setId(1L);
        guest.setEmail("guest@example.com");
        when(users.findAllById(any())).thenReturn(List.of(guest));

        PriceDropAlertJob job = new PriceDropAlertJob(favorites, rooms, users, email, true, "http://localhost:7071/");

        assertEquals(1, job.sendAlerts());
        verify(email).sendPriceDropNotice(eq(guest), anyList(), eq("http://localhost:7071/profile#favorites"));
        assertEquals(usd("75"), cheaper.getAlertedPrice());
        assertNull(hidden.getAlertedPrice());

        // Same price next day: nothing new to say.
        org.mockito.Mockito.clearInvocations(email);
        assertEquals(0, job.sendAlerts());
        verify(email, never()).sendPriceDropNotice(any(), anyList(), anyString());
    }

    private static Favorite favorite(Long userId, Long roomId, String savedPrice) {
        Favorite favorite = new Favorite();
        favorite.setUserId(userId);
        favorite.setRoomId(roomId);
        favorite.setSavedTitle("Listing " + roomId);
        favorite.setSavedPrice(usd(savedPrice));
        return favorite;
    }

    private static Room room(Long id, String price, RoomModerationStatus status) {
        Room room = new Room();
        room.setId(id);
        room.setRoomPrice(usd(price));
        room.setModerationStatus(status);
        return room;
    }
}
