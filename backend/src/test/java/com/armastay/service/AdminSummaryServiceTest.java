package com.armastay.service;

import com.armastay.dto.AdminSummary;
import com.armastay.dto.Response;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.repository.BookingRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.service.implementations.AdminSummaryService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminSummaryServiceTest {

    @Mock
    private RoomRepository roomRepository;
    @Mock
    private BookingRepository bookingRepository;

    @Test
    void countsPendingQueueLiveHoldsAndConfirmedFromTheLastSevenDays() {
        Instant now = Instant.parse("2026-10-30T10:00:00Z");
        when(roomRepository.countByModerationStatus(RoomModerationStatus.PENDING)).thenReturn(2L);
        when(bookingRepository.countByStatusAndCreatedAtAfter(
                BookingStatus.PENDING_PAYMENT,
                now.minus(BookingStatus.PENDING_HOLD)
        )).thenReturn(1L);
        when(bookingRepository.countByStatusAndCreatedAtAfter(
                BookingStatus.CONFIRMED,
                now.minus(AdminSummaryService.WEEK)
        )).thenReturn(4L);

        Response response = new AdminSummaryService(roomRepository, bookingRepository).summaryAt(now);

        AdminSummary summary = (AdminSummary) response.getData();
        assertEquals(200, response.getStatusCode());
        assertEquals(2L, summary.getPendingListings());
        assertEquals(1L, summary.getAwaitingPayment());
        assertEquals(4L, summary.getConfirmedThisWeek());
        verify(roomRepository).countByModerationStatus(RoomModerationStatus.PENDING);
    }
}
