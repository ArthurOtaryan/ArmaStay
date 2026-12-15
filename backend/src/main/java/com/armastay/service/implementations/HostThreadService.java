package com.armastay.service.implementations;

import com.armastay.dto.HostThreadDTO;
import com.armastay.dto.HostThreadMessageDTO;
import com.armastay.dto.Response;
import com.armastay.entity.Booking;
import com.armastay.entity.HostThread;
import com.armastay.entity.HostThreadMessage;
import com.armastay.entity.Room;
import com.armastay.entity.User;
import com.armastay.exception.OurException;
import com.armastay.repository.BookingRepository;
import com.armastay.repository.HostThreadMessageRepository;
import com.armastay.repository.HostThreadRepository;
import com.armastay.security.AuthenticatedUserResolver;
import com.armastay.service.hostchat.HostThreadAccess;
import com.armastay.service.hostchat.HostThreadBookingNote;
import com.armastay.service.hostchat.HostThreadBookingPicker;
import com.armastay.service.hostchat.HostThreadMessageValidator;
import com.armastay.service.interfaces.IHostThreadService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class HostThreadService implements IHostThreadService {

    private static final int PREVIEW_LENGTH = 140;

    private final AuthenticatedUserResolver authenticatedUserResolver;
    private final HostThreadAccess hostThreadAccess;
    private final HostThreadRepository hostThreadRepository;
    private final HostThreadMessageRepository hostThreadMessageRepository;
    private final HostThreadMessageValidator hostThreadMessageValidator;
    private final BookingRepository bookingRepository;

    public HostThreadService(
            AuthenticatedUserResolver authenticatedUserResolver,
            HostThreadAccess hostThreadAccess,
            HostThreadRepository hostThreadRepository,
            HostThreadMessageRepository hostThreadMessageRepository,
            HostThreadMessageValidator hostThreadMessageValidator,
            BookingRepository bookingRepository
    ) {
        this.authenticatedUserResolver = authenticatedUserResolver;
        this.hostThreadAccess = hostThreadAccess;
        this.hostThreadRepository = hostThreadRepository;
        this.hostThreadMessageRepository = hostThreadMessageRepository;
        this.hostThreadMessageValidator = hostThreadMessageValidator;
        this.bookingRepository = bookingRepository;
    }

    @Override
    @Transactional
    public Response openForRoom(String userEmail, Long roomId) {
        try {
            User guest = authenticatedUserResolver.requireUserByEmail(userEmail);
            hostThreadAccess.requireGuestSession();
            Room room = hostThreadAccess.requireMessageableRoom(roomId, guest);
            HostThread thread = hostThreadRepository.findByGuestIdAndRoomId(guest.getId(), room.getId())
                    .orElseGet(() -> createThread(guest, room));
            Response response = new Response();
            response.setStatusCode(200);
            response.setMessage("successful");
            Map<String, Booking> bookings = bookingsFor(List.of(thread));
            response.setHostThread(toThreadDto(thread, guest, bookings.get(pairKey(thread))));
            return response;
        } catch (OurException exception) {
            return fail(exception);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Response list(String userEmail) {
        try {
            User user = authenticatedUserResolver.requireUserByEmail(userEmail);
            hostThreadAccess.requireInboxRole();
            List<HostThread> threads = new ArrayList<>(hostThreadAccess.isGuestInbox()
                    ? hostThreadRepository.findByGuestIdOrderByLastMessageAtDesc(user.getId())
                    : hostThreadRepository.findByHostIdOrderByLastMessageAtDesc(user.getId()));
            threads.sort(Comparator
                    .comparing(HostThread::getLastMessageAt, Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(HostThread::getId, Comparator.nullsLast(Comparator.reverseOrder())));
            Map<String, Booking> bookings = bookingsFor(threads);
            List<HostThreadDTO> dtos = threads.stream()
                    .map(thread -> toThreadDto(thread, user, bookings.get(pairKey(thread))))
                    .toList();
            long unread = dtos.stream().mapToLong(HostThreadDTO::getUnreadCount).sum();
            Response response = new Response();
            response.setStatusCode(200);
            response.setMessage("successful");
            response.setHostThreadList(dtos);
            response.setUnreadCount(unread);
            return response;
        } catch (OurException exception) {
            return fail(exception);
        }
    }

    @Override
    @Transactional
    public Response messages(String userEmail, Long threadId, Integer page, Integer size) {
        try {
            User user = authenticatedUserResolver.requireUserByEmail(userEmail);
            HostThread thread = hostThreadAccess.requireParticipant(threadId, user);
            hostThreadMessageRepository.markIncomingRead(thread.getId(), user.getId(), LocalDateTime.now());
            int pageNumber = hostThreadMessageValidator.normalizePage(page);
            int pageSize = hostThreadMessageValidator.normalizePageSize(size);
            Page<HostThreadMessage> messagePage = hostThreadMessageRepository.findByThreadIdOrderByIdDesc(
                    thread.getId(), PageRequest.of(pageNumber, pageSize));
            List<HostThreadMessageDTO> messages = new ArrayList<>(messagePage.getContent().stream()
                    .map(message -> toMessageDto(message, user))
                    .toList());
            Collections.reverse(messages);
            Response response = new Response();
            response.setStatusCode(200);
            response.setMessage("successful");
            response.setHostThreadMessageList(messages);
            response.setTotalCount(messagePage.getTotalElements());
            return response;
        } catch (OurException exception) {
            return fail(exception);
        }
    }

    @Override
    @Transactional
    public Response send(String userEmail, Long threadId, String content) {
        try {
            User user = authenticatedUserResolver.requireUserByEmail(userEmail);
            HostThread thread = hostThreadAccess.requireParticipant(threadId, user);
            String normalized = hostThreadMessageValidator.validateAndNormalizeContent(content);
            HostThreadMessage message = new HostThreadMessage();
            message.setThread(thread);
            message.setSender(user);
            message.setContent(normalized);
            HostThreadMessage saved = hostThreadMessageRepository.save(message);
            thread.setLastMessageAt(saved.getCreatedAt() != null ? saved.getCreatedAt() : LocalDateTime.now());
            hostThreadRepository.save(thread);
            Response response = new Response();
            response.setStatusCode(200);
            response.setMessage("successful");
            response.setHostThreadMessage(toMessageDto(saved, user));
            return response;
        } catch (OurException exception) {
            return fail(exception);
        }
    }

    private HostThread createThread(User guest, Room room) {
        HostThread thread = new HostThread();
        thread.setGuest(guest);
        thread.setHost(room.getOwner());
        thread.setRoom(room);
        LocalDateTime now = LocalDateTime.now();
        thread.setCreatedAt(now);
        thread.setLastMessageAt(now);
        try {
            return hostThreadRepository.save(thread);
        } catch (DataIntegrityViolationException exception) {
            return hostThreadRepository.findByGuestIdAndRoomId(guest.getId(), room.getId())
                    .orElseThrow(() -> new OurException(HostThreadAccess.THREAD_NOT_FOUND, 404));
        }
    }

    private Map<String, Booking> bookingsFor(List<HostThread> threads) {
        Set<Long> guestIds = new HashSet<>();
        Set<Long> roomIds = new HashSet<>();
        for (HostThread thread : threads) {
            if (thread.getGuest() != null && thread.getGuest().getId() != null) {
                guestIds.add(thread.getGuest().getId());
            }
            if (thread.getRoom() != null && thread.getRoom().getId() != null) {
                roomIds.add(thread.getRoom().getId());
            }
        }
        if (guestIds.isEmpty() || roomIds.isEmpty()) {
            return Map.of();
        }
        List<Booking> found = bookingRepository.findByUser_IdInAndRoom_IdIn(guestIds, roomIds);
        if (found == null || found.isEmpty()) {
            return Map.of();
        }
        Map<String, List<Booking>> grouped = new HashMap<>();
        for (Booking booking : found) {
            if (booking.getUser() == null || booking.getUser().getId() == null
                    || booking.getRoom() == null || booking.getRoom().getId() == null) {
                continue;
            }
            if (!guestIds.contains(booking.getUser().getId()) || !roomIds.contains(booking.getRoom().getId())) {
                continue;
            }
            grouped.computeIfAbsent(pairKey(booking.getUser().getId(), booking.getRoom().getId()), key -> new ArrayList<>())
                    .add(booking);
        }
        Instant now = Instant.now();
        Map<String, Booking> picked = new HashMap<>();
        for (HostThread thread : threads) {
            String key = pairKey(thread);
            if (key == null || picked.containsKey(key)) {
                continue;
            }
            HostThreadBookingPicker.pick(grouped.get(key), now).ifPresent(booking -> picked.put(key, booking));
        }
        return picked;
    }

    private static String pairKey(HostThread thread) {
        if (thread.getGuest() == null || thread.getGuest().getId() == null
                || thread.getRoom() == null || thread.getRoom().getId() == null) {
            return null;
        }
        return pairKey(thread.getGuest().getId(), thread.getRoom().getId());
    }

    private static String pairKey(Long guestId, Long roomId) {
        return guestId + ":" + roomId;
    }

    private HostThreadDTO toThreadDto(HostThread thread, User viewer, Booking booking) {
        HostThreadDTO dto = new HostThreadDTO();
        dto.setId(thread.getId());
        Room room = thread.getRoom();
        if (room != null) {
            dto.setRoomId(room.getId());
            dto.setHotelName(room.getHotelName());
            dto.setRoomType(room.getRoomType());
            dto.setCity(room.getCity());
            dto.setPropertyKind(room.getPropertyKind());
        }
        User peer = viewer != null && thread.getGuest() != null && viewer.getId().equals(thread.getGuest().getId())
                ? thread.getHost()
                : thread.getGuest();
        dto.setPeerName(displayName(peer));
        dto.setLastMessageAt(thread.getLastMessageAt());
        if (thread.getId() != null && viewer != null && viewer.getId() != null) {
            hostThreadMessageRepository.findFirstByThreadIdAndSystemNoteFalseOrderByIdDesc(thread.getId())
                    .ifPresent(message -> dto.setLastMessage(preview(message.getContent())));
            dto.setUnreadCount(hostThreadMessageRepository
                    .countByThreadIdAndSenderIdNotAndReadAtIsNull(thread.getId(), viewer.getId()));
        }
        applyBooking(dto, booking);
        return dto;
    }

    private void applyBooking(HostThreadDTO dto, Booking booking) {
        if (booking == null) {
            return;
        }
        dto.setBookingId(booking.getId());
        dto.setBookingConfirmationCode(booking.getBookingConfirmationCode());
        dto.setBookingStatus(booking.getStatus());
        dto.setCheckInDate(booking.getCheckInDate());
        dto.setCheckOutDate(booking.getCheckOutDate());
    }

    private HostThreadMessageDTO toMessageDto(HostThreadMessage message, User viewer) {
        HostThreadMessageDTO dto = new HostThreadMessageDTO();
        dto.setId(message.getId());
        if (message.getThread() != null) {
            dto.setThreadId(message.getThread().getId());
        }
        if (message.isSystemNote()) {
            dto.setSystemNote(true);
            dto.setMine(false);
            HostThreadBookingNote.decodeEvent(message.getContent()).ifPresent(line -> {
                dto.setEventNoteKind(line.kind());
                dto.setEventTitle(line.eventTitle());
                dto.setBookingConfirmationCode(line.code());
                dto.setCheckInDate(line.newCheckIn());
                dto.setCheckOutDate(line.newCheckOut());
            });
            HostThreadBookingNote.decode(message.getContent()).ifPresent(line -> {
                dto.setBookingStatus(line.status());
                dto.setCheckInDate(line.checkIn());
                dto.setCheckOutDate(line.checkOut());
                dto.setBookingConfirmationCode(line.code());
            });
            dto.setCreatedAt(message.getCreatedAt());
            return dto;
        }
        if (message.getSender() != null) {
            dto.setSenderId(message.getSender().getId());
            dto.setMine(viewer != null && viewer.getId() != null && viewer.getId().equals(message.getSender().getId()));
        }
        dto.setContent(message.getContent());
        dto.setCreatedAt(message.getCreatedAt());
        return dto;
    }

    private String displayName(User user) {
        if (user == null) {
            return "";
        }
        String first = user.getFirstName() == null ? "" : user.getFirstName().trim();
        String last = user.getLastName() == null ? "" : user.getLastName().trim();
        return (first + " " + last).trim();
    }

    private String preview(String content) {
        if (content == null) {
            return null;
        }
        String trimmed = content.trim();
        if (trimmed.length() <= PREVIEW_LENGTH) {
            return trimmed;
        }
        return trimmed.substring(0, PREVIEW_LENGTH - 3) + "...";
    }

    private Response fail(OurException exception) {
        Response response = new Response();
        response.setStatusCode(exception.getStatusCode());
        response.setMessage(exception.getMessage());
        return response;
    }
}
