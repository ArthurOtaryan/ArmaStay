package com.armastay.service;

import com.armastay.dto.HostThreadDTO;
import com.armastay.dto.HostThreadMessageDTO;
import com.armastay.dto.Response;
import com.armastay.entity.Booking;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.HostThread;
import com.armastay.entity.HostThreadMessage;
import com.armastay.entity.Room;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.entity.User;
import com.armastay.repository.BookingRepository;
import com.armastay.repository.HostThreadMessageRepository;
import com.armastay.repository.HostThreadRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.security.AuthenticatedUserResolver;
import com.armastay.service.hostchat.HostThreadAccess;
import com.armastay.service.hostchat.HostThreadMessageValidator;
import com.armastay.service.implementations.HostThreadService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HostThreadServiceTest {

    @Mock
    private RoomRepository roomRepository;
    @Mock
    private HostThreadRepository hostThreadRepository;
    @Mock
    private HostThreadMessageRepository hostThreadMessageRepository;
    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private AuthenticatedUserResolver authenticatedUserResolver;

    private HostThreadService hostThreadService;
    private User guest;
    private User host;
    private User otherGuest;
    private User otherHost;
    private Room room;
    private HostThread thread;

    @BeforeEach
    void setUp() {
        HostThreadAccess access = new HostThreadAccess(roomRepository, hostThreadRepository);
        hostThreadService = new HostThreadService(
                authenticatedUserResolver,
                access,
                hostThreadRepository,
                hostThreadMessageRepository,
                new HostThreadMessageValidator(),
                bookingRepository
        );

        guest = user(1L, "guest@example.com", "Ani", "Petrosyan");
        host = user(2L, "host@example.com", "Arman", "Hakobyan");
        otherGuest = user(3L, "other-guest@example.com", "Lilit", "Sargsyan");
        otherHost = user(4L, "other-host@example.com", "Narek", "Grigoryan");

        room = new Room();
        room.setId(8L);
        room.setHotelName("Cascade Plaza Hotel");
        room.setRoomType("Deluxe");
        room.setCity("Yerevan");
        room.setModerationStatus(RoomModerationStatus.APPROVED);
        room.setOwner(host);

        thread = new HostThread();
        thread.setId(10L);
        thread.setGuest(guest);
        thread.setHost(host);
        thread.setRoom(room);
        thread.setCreatedAt(LocalDateTime.now().minusHours(2));
        thread.setLastMessageAt(LocalDateTime.now().minusHours(1));
    }

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void guestOpensThreadAndWrites_hostReadsAndReplies() {
        login(guest, "USER");
        when(authenticatedUserResolver.requireUserByEmail(guest.getEmail())).thenReturn(guest);
        when(roomRepository.findById(8L)).thenReturn(Optional.of(room));
        when(hostThreadRepository.findByGuestIdAndRoomId(1L, 8L)).thenReturn(Optional.empty());
        when(hostThreadRepository.save(any(HostThread.class))).thenAnswer(invocation -> {
            HostThread saved = invocation.getArgument(0);
            saved.setId(10L);
            return saved;
        });
        when(hostThreadMessageRepository.findFirstByThreadIdAndSystemNoteFalseOrderByIdDesc(10L)).thenReturn(Optional.empty());
        when(hostThreadMessageRepository.countByThreadIdAndSenderIdNotAndReadAtIsNull(10L, 1L)).thenReturn(0L);

        Response opened = hostThreadService.openForRoom(guest.getEmail(), 8L);
        assertEquals(200, opened.getStatusCode());
        assertEquals(10L, opened.getHostThread().getId());
        assertEquals("Arman Hakobyan", opened.getHostThread().getPeerName());

        when(hostThreadRepository.findWithPartiesById(10L)).thenReturn(Optional.of(thread));
        when(hostThreadMessageRepository.save(any(HostThreadMessage.class))).thenAnswer(invocation -> {
            HostThreadMessage message = invocation.getArgument(0);
            message.setId(100L);
            message.setCreatedAt(LocalDateTime.now());
            return message;
        });
        when(hostThreadRepository.save(thread)).thenReturn(thread);

        Response sent = hostThreadService.send(guest.getEmail(), 10L, "Is the room free this weekend?");
        assertEquals(200, sent.getStatusCode());
        assertEquals("Is the room free this weekend?", sent.getHostThreadMessage().getContent());
        assertTrue(sent.getHostThreadMessage().isMine());

        login(host, "LANDLORD");
        when(authenticatedUserResolver.requireUserByEmail(host.getEmail())).thenReturn(host);
        HostThreadMessage guestMessage = sent.getHostThreadMessage() == null ? null : messageFrom(sent);
        when(hostThreadMessageRepository.findByThreadIdOrderByIdDesc(eq(10L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(stored(guestMessage))));

        Response history = hostThreadService.messages(host.getEmail(), 10L, 0, 20);
        assertEquals(200, history.getStatusCode());
        verify(hostThreadMessageRepository).markIncomingRead(eq(10L), eq(2L), any(LocalDateTime.class));
        assertEquals(1, history.getHostThreadMessageList().size());

        when(hostThreadMessageRepository.save(any(HostThreadMessage.class))).thenAnswer(invocation -> {
            HostThreadMessage message = invocation.getArgument(0);
            message.setId(101L);
            message.setCreatedAt(LocalDateTime.now());
            return message;
        });

        Response reply = hostThreadService.send(host.getEmail(), 10L, "Yes, it is free.");
        assertEquals(200, reply.getStatusCode());
        assertEquals("Yes, it is free.", reply.getHostThreadMessage().getContent());
        assertEquals(2L, reply.getHostThreadMessage().getSenderId());
        assertTrue(reply.getHostThreadMessage().isMine());
    }

    @Test
    void otherGuestAndOtherHostCannotSeeThread() {
        when(hostThreadRepository.findWithPartiesById(10L)).thenReturn(Optional.of(thread));

        login(otherGuest, "USER");
        when(authenticatedUserResolver.requireUserByEmail(otherGuest.getEmail())).thenReturn(otherGuest);
        Response guestDenied = hostThreadService.messages(otherGuest.getEmail(), 10L, 0, 20);
        assertEquals(404, guestDenied.getStatusCode());
        assertEquals("Thread not found", guestDenied.getMessage());

        login(otherHost, "LANDLORD");
        when(authenticatedUserResolver.requireUserByEmail(otherHost.getEmail())).thenReturn(otherHost);
        Response hostDenied = hostThreadService.send(otherHost.getEmail(), 10L, "Hello");
        assertEquals(404, hostDenied.getStatusCode());
        assertEquals("Thread not found", hostDenied.getMessage());
        verify(hostThreadMessageRepository, never()).save(any());
    }

    @Test
    void guestCannotMessageOwnListing() {
        login(guest, "USER");
        when(authenticatedUserResolver.requireUserByEmail(guest.getEmail())).thenReturn(guest);
        room.setOwner(guest);
        when(roomRepository.findById(8L)).thenReturn(Optional.of(room));

        Response response = hostThreadService.openForRoom(guest.getEmail(), 8L);

        assertEquals(400, response.getStatusCode());
        assertEquals("You cannot message your own listing", response.getMessage());
        verify(hostThreadRepository, never()).save(any());
    }

    @Test
    void blankAndTooLongMessagesAreRejected() {
        login(guest, "USER");
        when(authenticatedUserResolver.requireUserByEmail(guest.getEmail())).thenReturn(guest);
        when(hostThreadRepository.findWithPartiesById(10L)).thenReturn(Optional.of(thread));

        Response blank = hostThreadService.send(guest.getEmail(), 10L, "   ");
        assertEquals(400, blank.getStatusCode());
        assertEquals("Message content is required", blank.getMessage());

        Response tooLong = hostThreadService.send(guest.getEmail(), 10L, "a".repeat(2001));
        assertEquals(400, tooLong.getStatusCode());
        assertTrue(tooLong.getMessage().contains("2000"));
        verify(hostThreadMessageRepository, never()).save(any());
    }

    @Test
    void listIsSortedByLastMessageAndCountsUnread() {
        login(guest, "USER");
        when(authenticatedUserResolver.requireUserByEmail(guest.getEmail())).thenReturn(guest);

        HostThread older = new HostThread();
        older.setId(1L);
        older.setGuest(guest);
        older.setHost(host);
        older.setRoom(room);
        older.setLastMessageAt(LocalDateTime.now().minusDays(2));

        HostThread newer = new HostThread();
        newer.setId(2L);
        newer.setGuest(guest);
        newer.setHost(host);
        newer.setRoom(room);
        newer.setLastMessageAt(LocalDateTime.now());

        when(hostThreadRepository.findByGuestIdOrderByLastMessageAtDesc(1L)).thenReturn(List.of(older, newer));
        when(hostThreadMessageRepository.findFirstByThreadIdAndSystemNoteFalseOrderByIdDesc(1L))
                .thenReturn(Optional.of(textMessage(older, host, "Old note")));
        when(hostThreadMessageRepository.findFirstByThreadIdAndSystemNoteFalseOrderByIdDesc(2L))
                .thenReturn(Optional.of(textMessage(newer, host, "Newest note")));
        when(hostThreadMessageRepository.countByThreadIdAndSenderIdNotAndReadAtIsNull(1L, 1L)).thenReturn(0L);
        when(hostThreadMessageRepository.countByThreadIdAndSenderIdNotAndReadAtIsNull(2L, 1L)).thenReturn(2L);

        Response response = hostThreadService.list(guest.getEmail());

        assertEquals(200, response.getStatusCode());
        assertEquals(2, response.getHostThreadList().size());
        HostThreadDTO first = response.getHostThreadList().get(0);
        assertEquals(2L, first.getId());
        assertEquals("Newest note", first.getLastMessage());
        assertEquals(2L, first.getUnreadCount());
        assertEquals(0L, response.getHostThreadList().get(1).getUnreadCount());
        assertEquals(2L, response.getUnreadCount());
    }

    @Test
    void listShowsLiveBookingAndIgnoresAnotherGuestsStay() {
        login(guest, "USER");
        when(authenticatedUserResolver.requireUserByEmail(guest.getEmail())).thenReturn(guest);
        when(hostThreadRepository.findByGuestIdOrderByLastMessageAtDesc(1L)).thenReturn(List.of(thread));
        when(hostThreadMessageRepository.findFirstByThreadIdAndSystemNoteFalseOrderByIdDesc(10L)).thenReturn(Optional.empty());
        when(hostThreadMessageRepository.countByThreadIdAndSenderIdNotAndReadAtIsNull(10L, 1L)).thenReturn(0L);

        Booking confirmed = stay(7L, guest, room, BookingStatus.CONFIRMED, "SEED-LIVE");
        Booking cancelled = stay(9L, guest, room, BookingStatus.CANCELLED, "SEED-OLD");
        Room otherRoom = new Room();
        otherRoom.setId(99L);
        Booking otherStay = stay(11L, otherGuest, otherRoom, BookingStatus.CONFIRMED, "SEED-OTHER");
        when(bookingRepository.findByUser_IdInAndRoom_IdIn(any(), any()))
                .thenReturn(List.of(cancelled, confirmed, otherStay));

        Response response = hostThreadService.list(guest.getEmail());

        HostThreadDTO dto = response.getHostThreadList().get(0);
        assertEquals(7L, dto.getBookingId());
        assertEquals("SEED-LIVE", dto.getBookingConfirmationCode());
        assertEquals(BookingStatus.CONFIRMED, dto.getBookingStatus());
        assertEquals(LocalDate.of(2026, 10, 10), dto.getCheckInDate());
        assertEquals(LocalDate.of(2026, 10, 15), dto.getCheckOutDate());
        assertNull(response.getHostThreadList().stream()
                .filter(item -> "SEED-OTHER".equals(item.getBookingConfirmationCode()))
                .findFirst()
                .orElse(null));
    }

    @Test
    void systemNoteIsNotAPersonMessage() {
        login(guest, "USER");
        when(authenticatedUserResolver.requireUserByEmail(guest.getEmail())).thenReturn(guest);
        when(hostThreadRepository.findWithPartiesById(10L)).thenReturn(Optional.of(thread));
        HostThreadMessage note = new HostThreadMessage();
        note.setId(50L);
        note.setThread(thread);
        note.setSystemNote(true);
        note.setContent("CONFIRMED|2026-10-31|2026-11-03|SEED-HOST-INCOMING");
        note.setCreatedAt(LocalDateTime.of(2026, 10, 30, 12, 0));
        when(hostThreadMessageRepository.findByThreadIdOrderByIdDesc(eq(10L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(note)));

        Response response = hostThreadService.messages(guest.getEmail(), 10L, 0, 20);

        HostThreadMessageDTO message = response.getHostThreadMessageList().get(0);
        assertEquals(true, message.isSystemNote());
        assertEquals(false, message.isMine());
        assertNull(message.getSenderId());
        assertNull(message.getContent());
        assertEquals(BookingStatus.CONFIRMED, message.getBookingStatus());
        assertEquals(LocalDate.of(2026, 10, 31), message.getCheckInDate());
        assertEquals("SEED-HOST-INCOMING", message.getBookingConfirmationCode());
    }

    private Booking stay(Long id, User guestUser, Room stayRoom, BookingStatus status, String code) {
        Booking booking = new Booking();
        booking.setId(id);
        booking.setUser(guestUser);
        booking.setRoom(stayRoom);
        booking.setStatus(status);
        booking.setCreatedAt(Instant.parse("2026-10-01T08:00:00Z"));
        booking.setBookingConfirmationCode(code);
        booking.setCheckInDate(LocalDate.of(2026, 10, 10));
        booking.setCheckOutDate(LocalDate.of(2026, 10, 15));
        return booking;
    }

    private HostThreadMessage stored(HostThreadMessage source) {
        HostThreadMessage message = new HostThreadMessage();
        message.setId(100L);
        message.setThread(thread);
        message.setSender(guest);
        message.setContent("Is the room free this weekend?");
        message.setCreatedAt(LocalDateTime.now());
        if (source != null && source.getContent() != null) {
            message.setContent(source.getContent());
        }
        return message;
    }

    private HostThreadMessage messageFrom(Response response) {
        HostThreadMessage message = new HostThreadMessage();
        message.setContent(response.getHostThreadMessage().getContent());
        return message;
    }

    private HostThreadMessage textMessage(HostThread ownerThread, User sender, String content) {
        HostThreadMessage message = new HostThreadMessage();
        message.setThread(ownerThread);
        message.setSender(sender);
        message.setContent(content);
        message.setCreatedAt(LocalDateTime.now());
        return message;
    }

    private void login(User user, String role) {
        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                user.getEmail(),
                null,
                List.of(new SimpleGrantedAuthority(role))
        );
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }

    private User user(Long id, String email, String firstName, String lastName) {
        User user = new User();
        user.setId(id);
        user.setEmail(email);
        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setRole("USER");
        return user;
    }
}
