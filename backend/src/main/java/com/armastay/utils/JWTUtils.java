package com.armastay.utils;

import com.armastay.config.JwtProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.Jwts;
import com.armastay.entity.User;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.function.Function;

@Service
public class JWTUtils {

    private final long expirationTime;
    private final SecretKey key;

    public JWTUtils(JwtProperties jwtProperties) {
        if (!jwtProperties.isConfigured()) {
            throw new IllegalStateException("JWT secret is missing or shorter than " + JwtProperties.MIN_SECRET_LENGTH + " characters. Set JWT_SECRET in backend/.env");
        }

        try {
            byte[] keyBytes = jwtProperties.getSecret().getBytes(StandardCharsets.UTF_8);
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
            keyBytes = digest.digest(keyBytes);
            this.key = new SecretKeySpec(keyBytes, "HmacSHA256");
            this.expirationTime = jwtProperties.getExpirationMs();
        } catch (Exception e) {
            throw new RuntimeException("Failed to initialize JWT key", e);
        }
    }

    // Package-private getter for testing
    SecretKey getKey() {
        return key;
    }

    public String generateToken(UserDetails userDetails) {
        return generateToken(userDetails, userDetails.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .toList());
    }

    public String generateToken(UserDetails userDetails, List<String> authorities) {
        try {
            List<String> roles = (authorities == null || authorities.isEmpty())
                    ? userDetails.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList()
                    : authorities;
            return Jwts.builder()
                    .subject(userDetails.getUsername())
                    .claim("authorities", roles)
                    .claim("tokenVersion", tokenVersion(userDetails))
                    .issuedAt(new Date(System.currentTimeMillis()))
                    .expiration(new Date(System.currentTimeMillis() + expirationTime))
                    .signWith(key)
                    .compact();
        } catch (Exception e) {
            throw new RuntimeException("Failed to generate JWT token", e);
        }
    }

    public String extractUsername(String token) {
        try {
            return extractClaims(token, Claims::getSubject);
        } catch (ExpiredJwtException e) {
            return e.getClaims().getSubject();
        } catch (Exception e) {
            throw new RuntimeException("Failed to extract username from JWT token", e);
        }
    }

    @SuppressWarnings("unchecked")
    public List<String> extractAuthorities(String token) {
        try {
            Claims claims = extractAllClaims(token);
            return (List<String>) claims.get("authorities", List.class);
        } catch (ExpiredJwtException e) {
            return (List<String>) e.getClaims().get("authorities", List.class);
        } catch (Exception e) {
            throw new RuntimeException("Failed to extract authorities from JWT token", e);
        }
    }

    private Claims extractAllClaims(String token) {
        try {
            return Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (Exception e) {
            throw new RuntimeException("Failed to extract claims from JWT token", e);
        }
    }

    private <T> T extractClaims(String token, Function<Claims, T> claimsTFunction) {
        try {
            final Claims claims = extractAllClaims(token);
            return claimsTFunction.apply(claims);
        } catch (ExpiredJwtException e) {
            return claimsTFunction.apply(e.getClaims());
        }
    }

    public boolean isValidToken(String token, UserDetails userDetails) {
        try {
            final String username = extractUsername(token);
            if (!username.equals(userDetails.getUsername()) || isTokenExpired(token)) {
                return false;
            }
            if (userDetails instanceof User account) {
                return extractTokenVersion(token) == account.getTokenVersion();
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static int tokenVersion(UserDetails userDetails) {
        if (userDetails instanceof User account) {
            return account.getTokenVersion();
        }
        return 0;
    }

    private int extractTokenVersion(String token) {
        Object value = extractAllClaims(token).get("tokenVersion");
        if (value instanceof Number number) {
            return number.intValue();
        }
        return 0;
    }

    private boolean isTokenExpired(String token) {
        try {
            return extractClaims(token, Claims::getExpiration).before(new Date());
        } catch (ExpiredJwtException e) {
            return true;
        }
    }
}
