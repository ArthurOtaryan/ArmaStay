package com.armastay.dto;

import com.armastay.entity.Booking;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class CreateBookingRequestTest {

    @Test
    void toEntity_CopiesStayFieldsOnly() {
        CreateBookingRequest request = new CreateBookingRequest();
        request.setCheckInDate(LocalDate.now().plusDays(2));
        request.setCheckOutDate(LocalDate.now().plusDays(5));
        request.setNumOfAdults(2);
        request.setNumOfChildren(1);

        Booking booking = request.toEntity();

        assertEquals(request.getCheckInDate(), booking.getCheckInDate());
        assertEquals(request.getCheckOutDate(), booking.getCheckOutDate());
        assertEquals(2, booking.getNumOfAdults());
        assertEquals(1, booking.getNumOfChildren());
        assertNull(booking.getId());
        assertNull(booking.getPaymentIntentId());
        assertNull(booking.getBookingConfirmationCode());
    }
}
