package com.armastay.booking;

import com.armastay.service.interfaces.IBookingService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class PendingPaymentExpiryJobTest {

    @Mock
    private IBookingService bookingService;

    @InjectMocks
    private PendingPaymentExpiryJob pendingPaymentExpiryJob;

    @Test
    void expireStalePendingPayments_DelegatesToBookingService() {
        pendingPaymentExpiryJob.expireStalePendingPayments();
        verify(bookingService).expireStalePendingPayments();
    }
}
