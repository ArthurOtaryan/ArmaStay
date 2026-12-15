package com.armastay.utils;

import com.armastay.config.JwtProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collections;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class JWTUtilsTest {

    private JWTUtils jwtUtils;
    private UserDetails userDetails;

    @BeforeEach
    void setUp() {
        JwtProperties jwtProperties = new JwtProperties();
        jwtProperties.setSecret("test-jwt-secret-for-unit-tests-only");
        jwtProperties.setExpirationMs(1000L * 60 * 24 * 7);
        jwtUtils = new JWTUtils(jwtProperties);

        userDetails = new User(
            "test@example.com",
            "password",
            Collections.singletonList(new SimpleGrantedAuthority("ROLE_USER"))
        );
    }

    @Test
    void generateToken_ValidUserDetails_ReturnsValidToken() {
        String token = jwtUtils.generateToken(userDetails);

        assertNotNull(token);
        assertFalse(token.isEmpty());
    }

    @Test
    void extractUsername_ValidToken_ReturnsCorrectUsername() {
        String token = jwtUtils.generateToken(userDetails);

        String username = jwtUtils.extractUsername(token);

        assertEquals(userDetails.getUsername(), username);
    }

    @Test
    void extractAuthorities_ValidToken_ReturnsCorrectAuthorities() {
        String token = jwtUtils.generateToken(userDetails);

        List<String> authorities = jwtUtils.extractAuthorities(token);

        assertNotNull(authorities);
        assertEquals(1, authorities.size());
        assertEquals("ROLE_USER", authorities.get(0));
    }

    @Test
    void isValidToken_ValidTokenAndUserDetails_ReturnsTrue() {
        String token = jwtUtils.generateToken(userDetails);

        boolean isValid = jwtUtils.isValidToken(token, userDetails);

        assertTrue(isValid);
    }

    @Test
    void isValidToken_InvalidUserDetails_ReturnsFalse() {
        String token = jwtUtils.generateToken(userDetails);
        UserDetails differentUser = new User(
            "different@example.com",
            "password",
            Collections.singletonList(new SimpleGrantedAuthority("ROLE_USER"))
        );

        boolean isValid = jwtUtils.isValidToken(token, differentUser);

        assertFalse(isValid);
    }

    @Test
    void isValidToken_ExpiredToken_ReturnsFalse() {
        String expiredToken = Jwts.builder()
            .subject(userDetails.getUsername())
            .claim("authorities", userDetails.getAuthorities().stream()
                .map(authority -> authority.getAuthority())
                .toList())
            .issuedAt(new Date(System.currentTimeMillis() - 86400000))
            .expiration(new Date(System.currentTimeMillis() - 43200000))
            .signWith(jwtUtils.getKey())
            .compact();

        boolean isValid = jwtUtils.isValidToken(expiredToken, userDetails);

        assertFalse(isValid);
    }

    @Test
    void constructor_throwsWhenSecretMissing() {
        JwtProperties jwtProperties = new JwtProperties();
        jwtProperties.setSecret("");

        assertThrows(IllegalStateException.class, () -> new JWTUtils(jwtProperties));
    }
}
