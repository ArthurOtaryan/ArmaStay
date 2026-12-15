package com.armastay.controller;

import com.armastay.dto.PaymentIntentRequest;
import com.armastay.dto.Response;
import com.armastay.entity.User;
import com.armastay.security.AuthenticatedUserResolver;
import com.armastay.service.interfaces.IBookingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.time.LocalDate;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentControllerTest {

    @Mock
    private IBookingService bookingService;
    @Mock
    private AuthenticatedUserResolver authenticatedUserResolver;
    @InjectMocks
    private PaymentController paymentController;

    private User user;
    private PaymentIntentRequest stayRequest;

    @BeforeEach
    void setUp() {
        user = new User();
        user.setId(7L);
        stayRequest = new PaymentIntentRequest();
        stayRequest.setRoomId(3L);
        stayRequest.setCheckInDate(LocalDate.of(2026, 10, 10));
        stayRequest.setCheckOutDate(LocalDate.of(2026, 10, 15));
        stayRequest.setNumOfAdults(2);
        stayRequest.setNumOfChildren(0);
    }

    @Test
    void createPaymentIntent_UsesStayNotClientAmount() {
        Response success = new Response();
        success.setStatusCode(200);
        success.setMessage("Payment intent created successfully");
        success.setData(Map.of("clientSecret", "secret", "amountCents", 75000L));
        when(authenticatedUserResolver.requireCurrentUser()).thenReturn(user);
        when(bookingService.createCheckout(eq(7L), any(PaymentIntentRequest.class))).thenReturn(success);

        ResponseEntity<Response> response = paymentController.createPaymentIntent(stayRequest);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(200, response.getBody().getStatusCode());
        verify(bookingService).createCheckout(7L, stayRequest);
    }

    @Test
    void createPaymentIntent_MissingStayRejected() {
        Response missing = new Response();
        missing.setStatusCode(400);
        missing.setMessage("roomId, checkInDate and checkOutDate are required");
        when(authenticatedUserResolver.requireCurrentUser()).thenReturn(user);
        when(bookingService.createCheckout(eq(7L), any(PaymentIntentRequest.class))).thenReturn(missing);

        ResponseEntity<Response> response = paymentController.createPaymentIntent(new PaymentIntentRequest());

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals(400, response.getBody().getStatusCode());
        verify(bookingService).createCheckout(eq(7L), any(PaymentIntentRequest.class));
    }
}
