package com.armastay.trust;

import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;

/**
 * HMAC-SHA-256 with the secret salt: the same value gives the same hash, but without the salt nobody can check a
 * guessed IP address against the table (there are only 4 billion IPv4 addresses, a plain hash could be reversed).
 * The kind is part of the input, so a hash of one kind never equals a hash of another.
 */
@Component
public class SignalHasher {

    /** A short salt would be guessable; it is refused, like a missing one. */
    static final int MIN_SALT = 16;

    private final TrustProperties properties;

    public SignalHasher(TrustProperties properties) {
        this.properties = properties;
    }

    public boolean ready() {
        return properties.isEnabled() && properties.getHashSalt() != null && properties.getHashSalt().trim().length() >= MIN_SALT;
    }

    /** Null for a blank value or when there is no salt. */
    public String hash(String kind, String value) {
        if (!ready() || value == null || value.isBlank()) {
            return null;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(properties.getHashSalt().trim().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal((kind + "|" + value.trim()).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("HMAC-SHA-256 is not available", exception);
        }
    }
}
