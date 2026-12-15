package com.armastay.booking;

import com.armastay.service.interfaces.IBookingService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class PendingPaymentExpiryJob {

    private final IBookingService bookingService;

    public PendingPaymentExpiryJob(IBookingService bookingService) {
        this.bookingService = bookingService;
    }

    @Scheduled(fixedDelay = 60_000)
    public void expireStalePendingPayments() {
        bookingService.expireStalePendingPayments();
    }
}
