package com.armastay.dto;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.*;

class BookingDTOTest {

    @Test
    void testDefaultConstructor() {
        BookingDTO bookingDTO = new BookingDTO();
        assertNull(bookingDTO.getId());
        assertNull(bookingDTO.getCheckInDate());
        assertNull(bookingDTO.getCheckOutDate());
        assertEquals(0, bookingDTO.getNumOfAdults());
        assertEquals(0, bookingDTO.getNumOfChildren());
        assertEquals(0, bookingDTO.getTotalNumOfGuest());
        assertNull(bookingDTO.getBookingConfirmationCode());
        assertNull(bookingDTO.getTotalPrice());
        assertNull(bookingDTO.getDiscount());
        assertNull(bookingDTO.getUser());
        assertNull(bookingDTO.getRoom());
    }

    @Test
    void testSettersAndGetters() {
        BookingDTO bookingDTO = new BookingDTO();
        LocalDate checkIn = LocalDate.now();
        LocalDate checkOut = LocalDate.now().plusDays(3);
        UserDTO user = new UserDTO();
        RoomDTO room = new RoomDTO();
        
        bookingDTO.setId(1L);
        bookingDTO.setCheckInDate(checkIn);
        bookingDTO.setCheckOutDate(checkOut);
        bookingDTO.setNumOfAdults(2);
        bookingDTO.setNumOfChildren(1);
        bookingDTO.setTotalNumOfGuest(3);
        bookingDTO.setBookingConfirmationCode("ABC123");
        bookingDTO.setTotalPrice(new BigDecimal("300.00"));
        bookingDTO.setDiscount(new BigDecimal("30.00"));
        bookingDTO.setUser(user);
        bookingDTO.setRoom(room);

        assertEquals(1L, bookingDTO.getId());
        assertEquals(checkIn, bookingDTO.getCheckInDate());
        assertEquals(checkOut, bookingDTO.getCheckOutDate());
        assertEquals(2, bookingDTO.getNumOfAdults());
        assertEquals(1, bookingDTO.getNumOfChildren());
        assertEquals(3, bookingDTO.getTotalNumOfGuest());
        assertEquals("ABC123", bookingDTO.getBookingConfirmationCode());
        assertEquals(new BigDecimal("300.00"), bookingDTO.getTotalPrice());
        assertEquals(new BigDecimal("30.00"), bookingDTO.getDiscount());
        assertEquals(user, bookingDTO.getUser());
        assertEquals(room, bookingDTO.getRoom());
    }

    @Test
    void testEqualsAndHashCode() {
        BookingDTO bookingDTO1 = new BookingDTO();
        bookingDTO1.setId(1L);
        bookingDTO1.setBookingConfirmationCode("ABC123");
        bookingDTO1.setTotalPrice(new BigDecimal("300.00"));

        BookingDTO bookingDTO2 = new BookingDTO();
        bookingDTO2.setId(1L);
        bookingDTO2.setBookingConfirmationCode("ABC123");
        bookingDTO2.setTotalPrice(new BigDecimal("300.00"));

        BookingDTO bookingDTO3 = new BookingDTO();
        bookingDTO3.setId(2L);
        bookingDTO3.setBookingConfirmationCode("DEF456");
        bookingDTO3.setTotalPrice(new BigDecimal("400.00"));

        assertEquals(bookingDTO1, bookingDTO2);
        assertNotEquals(bookingDTO1, bookingDTO3);
        assertEquals(bookingDTO1.hashCode(), bookingDTO2.hashCode());
        assertNotEquals(bookingDTO1.hashCode(), bookingDTO3.hashCode());
    }

    @Test
    void testToString() {
        BookingDTO bookingDTO = new BookingDTO();
        bookingDTO.setId(1L);
        bookingDTO.setBookingConfirmationCode("ABC123");
        bookingDTO.setTotalPrice(new BigDecimal("300.00"));
        bookingDTO.setNumOfAdults(2);
        bookingDTO.setNumOfChildren(1);

        String expected = "BookingDTO(id=1, checkInDate=null, checkOutDate=null, " +
                         "numOfAdults=2, numOfChildren=1, totalNumOfGuest=0, " +
                         "bookingConfirmationCode=ABC123, totalPrice=300.00, " +
                         "discount=null, paymentIntentId=null, status=null, linkedEventId=null, eventProtected=false, createdAt=null, user=null, room=null)";
        assertEquals(expected, bookingDTO.toString());
    }
} 