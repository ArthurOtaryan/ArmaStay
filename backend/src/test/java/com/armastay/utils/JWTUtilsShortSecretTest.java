package com.armastay.utils;

import com.armastay.config.JwtProperties;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;

class JWTUtilsShortSecretTest {

    @Test
    void refusesShortSecret() {
        JwtProperties properties = new JwtProperties();
        properties.setSecret("secret123");
        assertThrows(IllegalStateException.class, () -> new JWTUtils(properties));
    }
}
