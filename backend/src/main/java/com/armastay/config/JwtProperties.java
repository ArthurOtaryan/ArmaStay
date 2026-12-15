package com.armastay.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "jwt")
public class JwtProperties {

    private String secret;
    private long expirationMs = 1000L * 60 * 60 * 24;

    /** HS256 key: a short secret can be guessed offline from any issued token. */
    public static final int MIN_SECRET_LENGTH = 32;

    public boolean isConfigured() {
        return secret != null && secret.trim().length() >= MIN_SECRET_LENGTH;
    }
}
