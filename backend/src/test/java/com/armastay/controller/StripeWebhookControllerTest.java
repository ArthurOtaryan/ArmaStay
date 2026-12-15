package com.armastay.controller;

import com.armastay.dto.Response;
import com.armastay.payment.StripeWebhookVerifier;
import com.armastay.service.interfaces.IBookingService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StripeWebhookControllerTest {

    @Mock
    private StripeWebhookVerifier stripeWebhookVerifier;
    @Mock
    private IBookingService bookingService;
    @InjectMocks
    private StripeWebhookController stripeWebhookController;

    @Test
    void handle_ConfirmsSucceededPaymentWithoutUserCheck() {
        when(stripeWebhookVerifier.isConfigured()).thenReturn(true);
        when(stripeWebhookVerifier.succeededPaymentIntentId("payload", "sig")).thenReturn("pi_1");
        when(bookingService.confirmPaidBooking("pi_1", null)).thenReturn(new Response(200, "Booking successful"));

        ResponseEntity<String> response = stripeWebhookController.handle("payload", "sig");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(bookingService).confirmPaidBooking("pi_1", null);
    }

    @Test
    void handle_IgnoresOtherEvents() {
        when(stripeWebhookVerifier.isConfigured()).thenReturn(true);
        when(stripeWebhookVerifier.succeededPaymentIntentId("payload", "sig")).thenReturn(null);

        ResponseEntity<String> response = stripeWebhookController.handle("payload", "sig");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("ignored", response.getBody());
        verify(bookingService, never()).confirmPaidBooking(anyString(), any());
    }

    @Test
    void handle_RejectsInvalidSignature() {
        when(stripeWebhookVerifier.isConfigured()).thenReturn(true);
        when(stripeWebhookVerifier.succeededPaymentIntentId("payload", "bad"))
                .thenThrow(new IllegalArgumentException("Invalid Stripe signature"));

        ResponseEntity<String> response = stripeWebhookController.handle("payload", "bad");

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        verify(bookingService, never()).confirmPaidBooking(anyString(), any());
    }

    @Test
    void handle_MissingSecretReturns503() {
        when(stripeWebhookVerifier.isConfigured()).thenReturn(false);

        ResponseEntity<String> response = stripeWebhookController.handle("payload", "sig");

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.getStatusCode());
        verify(bookingService, never()).confirmPaidBooking(anyString(), any());
    }

    @Test
    void handle_ReturnsServerErrorWhenConfirmFails() {
        when(stripeWebhookVerifier.isConfigured()).thenReturn(true);
        when(stripeWebhookVerifier.succeededPaymentIntentId("payload", "sig")).thenReturn("pi_1");
        when(bookingService.confirmPaidBooking("pi_1", null))
                .thenReturn(new Response(502, "Could not refund Stripe payment. Booking was not cancelled."));

        ResponseEntity<String> response = stripeWebhookController.handle("payload", "sig");

        assertEquals(HttpStatus.BAD_GATEWAY, response.getStatusCode());
    }
}
