package com.armastay.service.implementations;

import com.armastay.dto.AdminSummary;
import com.armastay.dto.Response;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.repository.BookingRepository;
import com.armastay.repository.RoomRepository;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

@Service
public class AdminSummaryService {

    public static final Duration WEEK = Duration.ofDays(7);

    private final RoomRepository roomRepository;
    private final BookingRepository bookingRepository;

    public AdminSummaryService(RoomRepository roomRepository, BookingRepository bookingRepository) {
        this.roomRepository = roomRepository;
        this.bookingRepository = bookingRepository;
    }

    public Response summary() {
        return summaryAt(Instant.now());
    }

    public Response summaryAt(Instant now) {
        Instant at = now != null ? now : Instant.now();
        AdminSummary summary = new AdminSummary(
                roomRepository.countByModerationStatus(RoomModerationStatus.PENDING),
                bookingRepository.countByStatusAndCreatedAtAfter(
                        BookingStatus.PENDING_PAYMENT,
                        at.minus(BookingStatus.PENDING_HOLD)
                ),
                bookingRepository.countByStatusAndCreatedAtAfter(
                        BookingStatus.CONFIRMED,
                        at.minus(WEEK)
                )
        );
        Response response = new Response();
        response.setStatusCode(200);
        response.setMessage("successful");
        response.setData(summary);
        return response;
    }
}
