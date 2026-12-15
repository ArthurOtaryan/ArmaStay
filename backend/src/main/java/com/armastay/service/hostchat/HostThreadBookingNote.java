package com.armastay.service.hostchat;

import com.armastay.entity.Booking;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.HostThread;
import com.armastay.entity.HostThreadMessage;
import com.armastay.repository.HostThreadMessageRepository;
import com.armastay.repository.HostThreadRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

@Service
public class HostThreadBookingNote {

    private static final Logger log = LoggerFactory.getLogger(HostThreadBookingNote.class);

    private final HostThreadRepository hostThreadRepository;
    private final HostThreadMessageRepository hostThreadMessageRepository;

    public HostThreadBookingNote(
            HostThreadRepository hostThreadRepository,
            HostThreadMessageRepository hostThreadMessageRepository
    ) {
        this.hostThreadRepository = hostThreadRepository;
        this.hostThreadMessageRepository = hostThreadMessageRepository;
    }

    public void record(Booking booking) {
        try {
            write(booking);
        } catch (RuntimeException exception) {
            Long bookingId = booking == null ? null : booking.getId();
            log.error("Failed to note booking {} in the host thread: {}", bookingId, exception.getMessage());
        }
    }

    void write(Booking booking) {
        if (booking == null || booking.getUser() == null || booking.getUser().getId() == null
                || booking.getRoom() == null || booking.getRoom().getId() == null
                || booking.getStatus() == null || booking.getCheckInDate() == null
                || booking.getCheckOutDate() == null || booking.getBookingConfirmationCode() == null
                || booking.getBookingConfirmationCode().isBlank()) {
            return;
        }
        Optional<HostThread> thread = hostThreadRepository.findByGuestIdAndRoomId(
                booking.getUser().getId(), booking.getRoom().getId());
        if (thread.isEmpty()) {
            return;
        }
        HostThreadMessage message = new HostThreadMessage();
        message.setThread(thread.get());
        message.setSystemNote(true);
        message.setContent(encode(
                booking.getStatus(),
                booking.getCheckInDate(),
                booking.getCheckOutDate(),
                booking.getBookingConfirmationCode().trim()
        ));
        LocalDateTime now = LocalDateTime.now();
        message.setCreatedAt(now);
        message.setReadAt(now);
        hostThreadMessageRepository.save(message);
        thread.get().setLastMessageAt(now);
        hostThreadRepository.save(thread.get());
    }

    /**
     * A system note about the event a booking is linked to (EVP-4/5), shown to guest and host in their thread:
     * "EVENT|kind|code|event title|new check-in|new check-out" (dates may be empty). Never fails the caller.
     */
    public void recordEventNote(Booking booking, String kind, String eventTitle, LocalDate newCheckIn, LocalDate newCheckOut) {
        try {
            if (booking == null || booking.getUser() == null || booking.getRoom() == null
                    || booking.getBookingConfirmationCode() == null) {
                return;
            }
            Optional<HostThread> thread = hostThreadRepository.findByGuestIdAndRoomId(booking.getUser().getId(), booking.getRoom().getId());
            if (thread.isEmpty()) {
                return;
            }
            HostThreadMessage message = new HostThreadMessage();
            message.setThread(thread.get());
            message.setSystemNote(true);
            message.setContent(encodeEvent(kind, booking.getBookingConfirmationCode().trim(), eventTitle, newCheckIn, newCheckOut));
            LocalDateTime now = LocalDateTime.now();
            message.setCreatedAt(now);
            message.setReadAt(null);
            hostThreadMessageRepository.save(message);
            thread.get().setLastMessageAt(now);
            hostThreadRepository.save(thread.get());
        } catch (RuntimeException exception) {
            log.error("Failed to add an event note for booking {}: {}", booking == null ? null : booking.getId(), exception.getMessage());
        }
    }

    public static String encodeEvent(String kind, String code, String eventTitle, LocalDate newCheckIn, LocalDate newCheckOut) {
        String title = eventTitle == null ? "" : eventTitle.replace('|', '/');
        return "EVENT|" + kind + "|" + code + "|" + title + "|" + (newCheckIn == null ? "" : newCheckIn) + "|"
                + (newCheckOut == null ? "" : newCheckOut);
    }

    public static Optional<EventLine> decodeEvent(String content) {
        if (content == null || !content.startsWith("EVENT|")) {
            return Optional.empty();
        }
        String[] parts = content.split("\\|", -1);
        if (parts.length != 6) {
            return Optional.empty();
        }
        try {
            return Optional.of(new EventLine(parts[1], parts[2], parts[3],
                    parts[4].isEmpty() ? null : LocalDate.parse(parts[4]), parts[5].isEmpty() ? null : LocalDate.parse(parts[5])));
        } catch (RuntimeException exception) {
            return Optional.empty();
        }
    }

    public record EventLine(String kind, String code, String eventTitle, LocalDate newCheckIn, LocalDate newCheckOut) {
    }

    public static String encode(BookingStatus status, LocalDate checkIn, LocalDate checkOut, String code) {
        return status.name() + "|" + checkIn + "|" + checkOut + "|" + code;
    }

    public static Optional<StatusLine> decode(String content) {
        if (content == null) {
            return Optional.empty();
        }
        String[] parts = content.split("\\|", 4);
        if (parts.length != 4) {
            return Optional.empty();
        }
        try {
            return Optional.of(new StatusLine(
                    BookingStatus.valueOf(parts[0]),
                    LocalDate.parse(parts[1]),
                    LocalDate.parse(parts[2]),
                    parts[3]
            ));
        } catch (RuntimeException exception) {
            return Optional.empty();
        }
    }

    public record StatusLine(BookingStatus status, LocalDate checkIn, LocalDate checkOut, String code) {
    }
}
