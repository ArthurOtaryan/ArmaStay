package com.armastay.controller;

import com.armastay.dto.ConfirmPaymentRequest;
import com.armastay.dto.CreateBookingRequest;
import com.armastay.dto.Response;
import com.armastay.entity.Booking;
import com.armastay.entity.User;
import com.armastay.security.AuthenticatedUserResolver;
import com.armastay.service.interfaces.IBookingService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookingControllerTest {

    @Mock
    private IBookingService bookingService;

    @Mock
    private AuthenticatedUserResolver authenticatedUserResolver;

    @InjectMocks
    private BookingController bookingController;

    private CreateBookingRequest testBookingRequest;
    private Response successResponse;
    private Response errorResponse;

    @BeforeEach
    void setUp() {
        testBookingRequest = new CreateBookingRequest();
        testBookingRequest.setCheckInDate(LocalDate.now().plusDays(1));
        testBookingRequest.setCheckOutDate(LocalDate.now().plusDays(3));
        testBookingRequest.setNumOfAdults(2);
        testBookingRequest.setNumOfChildren(0);

        successResponse = new Response(200, "Success");
        errorResponse = new Response(400, "Error", null);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private User currentUser(Long id) {
        User user = new User();
        user.setId(id);
        return user;
    }

    @Test
    @WithMockUser(authorities = {"USER"})
    void saveBookings_Success() {
        // Arrange
        when(authenticatedUserResolver.requireCurrentUser()).thenReturn(currentUser(1L));
        when(bookingService.saveBooking(anyLong(), anyLong(), any(Booking.class)))
            .thenReturn(successResponse);

        // Act
        ResponseEntity<Response> response = bookingController.saveBookings(1L, 1L, testBookingRequest);

        // Assert
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(successResponse, response.getBody());
        verify(bookingService).saveBooking(eq(1L), eq(1L), any(Booking.class));
    }

    @Test
    @WithMockUser(authorities = {"USER"})
    void saveBookings_Error() {
        // Arrange
        when(authenticatedUserResolver.requireCurrentUser()).thenReturn(currentUser(1L));
        when(bookingService.saveBooking(anyLong(), anyLong(), any(Booking.class)))
            .thenReturn(errorResponse);

        // Act
        ResponseEntity<Response> response = bookingController.saveBookings(1L, 1L, testBookingRequest);

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals(errorResponse, response.getBody());
        verify(bookingService).saveBooking(eq(1L), eq(1L), any(Booking.class));
    }

    @Test
    @WithMockUser(authorities = {"USER"})
    void saveBookings_OverlapConflict() {
        when(authenticatedUserResolver.requireCurrentUser()).thenReturn(currentUser(1L));
        Response conflict = new Response(409, "Room not Available for selected date range");
        when(bookingService.saveBooking(anyLong(), anyLong(), any(Booking.class)))
            .thenReturn(conflict);

        ResponseEntity<Response> response = bookingController.saveBookings(1L, 1L, testBookingRequest);

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertEquals(conflict, response.getBody());
    }

    @Test
    void saveBookings_RejectsOtherUser() {
        when(authenticatedUserResolver.requireCurrentUser()).thenReturn(currentUser(1L));

        ResponseEntity<Response> response = bookingController.saveBookings(1L, 2L, testBookingRequest);

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        assertEquals(403, response.getBody().getStatusCode());
        verify(bookingService, never()).saveBooking(anyLong(), anyLong(), any(Booking.class));
    }

    @Test
    void saveBookings_AdminCanBookForOtherUser() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "admin@example.com",
                        "n/a",
                        List.of(new SimpleGrantedAuthority("ADMIN"))
                )
        );
        when(authenticatedUserResolver.requireCurrentUser()).thenReturn(currentUser(9L));
        when(bookingService.saveBooking(eq(1L), eq(2L), any(Booking.class))).thenReturn(successResponse);

        ResponseEntity<Response> response = bookingController.saveBookings(1L, 2L, testBookingRequest);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(bookingService).saveBooking(eq(1L), eq(2L), any(Booking.class));
    }

    @Test
    @WithMockUser(authorities = {"ADMIN"})
    void getAllBookings_Success() {
        // Arrange
        Response listResponse = new Response(200, "Success");
        when(bookingService.getAllBookings(null, null)).thenReturn(listResponse);

        // Act
        ResponseEntity<Response> response = bookingController.getAllBookings(null, null);

        // Assert
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(listResponse, response.getBody());
        verify(bookingService).getAllBookings(null, null);
    }

    @Test
    @WithMockUser
    void getBookingByConfirmationCode_Success() {
        // Arrange
        when(bookingService.findBookingByConfirmationCode(anyString(), any(), anyBoolean()))
            .thenReturn(successResponse);

        // Act
        ResponseEntity<Response> response = bookingController.getBookingByConfirmationCode("TEST123");

        // Assert
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(successResponse, response.getBody());
        verify(bookingService).findBookingByConfirmationCode(eq("TEST123"), isNull(), eq(false));
    }

    @Test
    @WithMockUser(authorities = {"USER"})
    void cancelBooking_Success() {
        when(authenticatedUserResolver.requireCurrentUser()).thenReturn(currentUser(1L));
        when(bookingService.cancelBooking(eq(1L), eq(1L), eq(false))).thenReturn(successResponse);

        ResponseEntity<Response> response = bookingController.cancelBooking(1L);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(successResponse, response.getBody());
        verify(bookingService).cancelBooking(1L, 1L, false);
    }

    @Test
    void cancelBooking_AdminPassesOverride() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "admin@example.com",
                        "n/a",
                        List.of(new SimpleGrantedAuthority("ADMIN"))
                )
        );
        when(authenticatedUserResolver.requireCurrentUser()).thenReturn(currentUser(9L));
        when(bookingService.cancelBooking(eq(1L), eq(9L), eq(true))).thenReturn(successResponse);

        ResponseEntity<Response> response = bookingController.cancelBooking(1L);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(bookingService).cancelBooking(1L, 9L, true);
    }

    @Test
    @WithMockUser(authorities = {"USER"})
    void abandonCheckout_Success() {
        User currentUser = new User();
        currentUser.setId(1L);
        when(authenticatedUserResolver.requireCurrentUser()).thenReturn(currentUser);
        when(bookingService.abandonCheckout(9L, 1L)).thenReturn(successResponse);

        ResponseEntity<Response> response = bookingController.abandonCheckout(9L);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(successResponse, response.getBody());
        verify(bookingService).abandonCheckout(9L, 1L);
    }

    @Test
    @WithMockUser(authorities = {"USER"})
    void confirmBooking_Success() {
        User currentUser = new User();
        currentUser.setId(1L);
        ConfirmPaymentRequest request = new ConfirmPaymentRequest();
        request.setPaymentIntentId("pi_1");
        when(authenticatedUserResolver.requireCurrentUser()).thenReturn(currentUser);
        when(bookingService.confirmPaidBooking("pi_1", 1L)).thenReturn(successResponse);

        ResponseEntity<Response> response = bookingController.confirmBooking(request);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(successResponse, response.getBody());
        verify(bookingService).confirmPaidBooking("pi_1", 1L);
        verify(bookingService, never()).saveBooking(anyLong(), anyLong(), any(Booking.class));
    }
} 