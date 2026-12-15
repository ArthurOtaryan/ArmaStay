package com.armastay.entity;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.Collection;

import static org.junit.jupiter.api.Assertions.*;

class UserTest {

    private User user;

    @BeforeEach
    void setUp() {
        user = new User();
        user.setId(1L);
        user.setEmail("test@example.com");
        user.setFirstName("John");
        user.setLastName("Doe");
        user.setCountryCode("+374");
        user.setPhoneNumber("12345678");
        user.setPassword("password123");
        user.setRole("ROLE_USER");

        user.updateFullPhoneNumber();
    }

    @Test
    void testUserCreation() {
        assertNotNull(user);
        assertEquals(1L, user.getId());
        assertEquals("test@example.com", user.getEmail());
        assertEquals("John", user.getFirstName());
        assertEquals("Doe", user.getLastName());
        assertEquals("+374", user.getCountryCode());
        assertEquals("12345678", user.getPhoneNumber());
        assertEquals("password123", user.getPassword());
        assertEquals("ROLE_USER", user.getRole());
    }

    @Test
    void jsonAndToString_omitPassword() throws Exception {
        com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        String json = mapper.writeValueAsString(user);
        assertFalse(json.contains("password123"));
        assertFalse(json.contains("\"password\""));
        assertFalse(user.toString().contains("password123"));
    }

    @Test
    void json_readsPasswordFromRegisterBody() throws Exception {
        com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        String body = "{\"email\":\"guest@example.com\",\"password\":\"Test1234!\","
                + "\"firstName\":\"Ann\",\"lastName\":\"Smith\",\"countryCode\":\"+374\",\"phoneNumber\":\"12345678\"}";
        User parsed = mapper.readValue(body, User.class);
        assertEquals("Test1234!", parsed.getPassword());
        assertEquals("guest@example.com", parsed.getEmail());
    }

    @Test
    void testFullPhoneNumberGeneration() {
        assertEquals("+37412345678", user.getFullPhoneNumber());
    }

    @Test
    void testUserDetailsInterface() {
        assertEquals("test@example.com", user.getUsername());
        assertTrue(user.isAccountNonExpired());
        assertTrue(user.isAccountNonLocked());
        assertTrue(user.isCredentialsNonExpired());
        assertTrue(user.isEnabled());
    }

    @Test
    void testAuthorities() {
        Collection<? extends SimpleGrantedAuthority> authorities = (Collection<? extends SimpleGrantedAuthority>) user.getAuthorities();
        assertNotNull(authorities);
        assertEquals(1, authorities.size());
        assertTrue(authorities.stream().anyMatch(auth -> auth.getAuthority().equals("ROLE_USER")));
    }

    @Test
    void testEmailUniqueness() {
        assertTrue(user.getEmail().equals("test@example.com"));
    }

    @Test
    void testPhoneNumberFormat() {
        assertTrue(user.getPhoneNumber().matches("^[0-9]{8,15}$"));
    }

    @Test
    void testCountryCodeFormat() {
        assertTrue(user.getCountryCode().matches("^\\+[0-9]{1,4}$"));
    }

    @Test
    void testBookingsListInitialization() {
        assertNotNull(user.getBookings());
        assertTrue(user.getBookings().isEmpty());
    }
} 