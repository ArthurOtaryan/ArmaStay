package com.armastay.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JWTAuthFilterPublicPathTest {

    private final JWTAuthFilter filter = new JWTAuthFilter();

    @Test
    void geoCatalogIsAnonymous() {
        assertTrue(filter.isPublicPath("/rooms/geo-catalog"));
        assertTrue(filter.isPublicPath("/rooms/cities"));
        assertFalse(filter.isPublicPath("/users/all"));
    }
}
