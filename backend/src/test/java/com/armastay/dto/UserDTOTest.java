package com.armastay.dto;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class UserDTOTest {

    @Test
    void testDefaultConstructor() {
        UserDTO userDTO = new UserDTO();
        assertNull(userDTO.getId());
        assertNull(userDTO.getEmail());
        assertNull(userDTO.getFirstName());
        assertNull(userDTO.getLastName());
        assertNull(userDTO.getCountryCode());
        assertNull(userDTO.getPhoneNumber());
        assertNull(userDTO.getFullPhoneNumber());
        assertNull(userDTO.getRole());
        assertNotNull(userDTO.getBookings());
        assertTrue(userDTO.getBookings().isEmpty());
    }

    @Test
    void testSettersAndGetters() {
        UserDTO userDTO = new UserDTO();
        List<BookingDTO> bookings = new ArrayList<>();
        BookingDTO booking = new BookingDTO();
        bookings.add(booking);
        
        userDTO.setId(1L);
        userDTO.setEmail("test@example.com");
        userDTO.setFirstName("John");
        userDTO.setLastName("Doe");
        userDTO.setCountryCode("+1");
        userDTO.setPhoneNumber("1234567890");
        userDTO.setFullPhoneNumber("+11234567890");
        userDTO.setRole("USER");
        userDTO.setBookings(bookings);

        assertEquals(1L, userDTO.getId());
        assertEquals("test@example.com", userDTO.getEmail());
        assertEquals("John", userDTO.getFirstName());
        assertEquals("Doe", userDTO.getLastName());
        assertEquals("+1", userDTO.getCountryCode());
        assertEquals("1234567890", userDTO.getPhoneNumber());
        assertEquals("+11234567890", userDTO.getFullPhoneNumber());
        assertEquals("USER", userDTO.getRole());
        assertEquals(1, userDTO.getBookings().size());
        assertEquals(booking, userDTO.getBookings().get(0));
    }

    @Test
    void testEqualsAndHashCode() {
        UserDTO userDTO1 = new UserDTO();
        userDTO1.setId(1L);
        userDTO1.setEmail("test@example.com");
        userDTO1.setFirstName("John");

        UserDTO userDTO2 = new UserDTO();
        userDTO2.setId(1L);
        userDTO2.setEmail("test@example.com");
        userDTO2.setFirstName("John");

        UserDTO userDTO3 = new UserDTO();
        userDTO3.setId(2L);
        userDTO3.setEmail("different@example.com");
        userDTO3.setFirstName("Jane");

        assertEquals(userDTO1, userDTO2);
        assertNotEquals(userDTO1, userDTO3);
        assertEquals(userDTO1.hashCode(), userDTO2.hashCode());
        assertNotEquals(userDTO1.hashCode(), userDTO3.hashCode());
    }

    @Test
    void testToString() {
        UserDTO userDTO = new UserDTO();
        userDTO.setId(1L);
        userDTO.setEmail("test@example.com");
        userDTO.setFirstName("John");
        userDTO.setLastName("Doe");
        userDTO.setRole("USER");

        String expected = "UserDTO(id=1, email=test@example.com, firstName=John, " +
                         "lastName=Doe, countryCode=null, phoneNumber=null, " +
                         "fullPhoneNumber=null, role=USER, profilePhotoUrl=null, bookings=[])";
        assertEquals(expected, userDTO.toString());
    }
} 