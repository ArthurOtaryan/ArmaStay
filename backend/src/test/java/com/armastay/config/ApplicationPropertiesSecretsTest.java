package com.armastay.config;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApplicationPropertiesSecretsTest {

    @Test
    void applicationProperties_usesEnvPlaceholders_notLiteralSecrets() throws Exception {
        Path file = Path.of("src/main/resources/application.properties");
        assertTrue(Files.isRegularFile(file), "application.properties must exist for this check");
        String content = Files.readString(file);

        assertFalse(content.contains("sk_"), "Stripe secret must not be inlined");
        assertFalse(content.contains("pk_test_"), "Stripe public key must not be inlined");
        assertTrue(content.contains("spring.profiles.active=${SPRING_PROFILES_ACTIVE:prod}"));
        assertTrue(content.contains("spring.datasource.password=${DB_PASSWORD:1111}"));
        assertTrue(content.contains("jwt.secret=${JWT_SECRET}"));
        assertTrue(content.contains("cloudinary.api_secret=${CLOUDINARY_API_SECRET}"));
        assertTrue(content.contains("stripe.secret.key=${STRIPE_SECRET_KEY}"));
        assertTrue(content.contains("recaptcha.secret.key=${RECAPTCHA_SECRET_KEY}"));
        assertTrue(content.contains("spring.jackson.time-zone=Asia/Yerevan"));
        assertTrue(content.contains("spring.jpa.properties.hibernate.jdbc.time_zone=Asia/Yerevan"));
    }

    @Test
    void springFactories_registersDotenvProcessor() throws Exception {
        Path file = Path.of("src/main/resources/META-INF/spring.factories");
        assertTrue(Files.isRegularFile(file), "spring.factories is required on Spring Boot 3.2");
        String content = Files.readString(file);
        assertTrue(content.contains("DotenvEnvironmentPostProcessor"));
    }

    @Test
    void envExample_hasNoCommittedSecrets() throws Exception {
        Path file = Path.of(".env.example");
        assertTrue(Files.isRegularFile(file), ".env.example must exist");
        List<String> lines = Files.readAllLines(file);
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#") || !trimmed.contains("=")) {
                continue;
            }
            String value = trimmed.substring(trimmed.indexOf('=') + 1).trim();
            assertFalse("1111".equals(value), ".env.example must not ship DB password 1111");
            assertFalse(value.startsWith("sk_test_") && value.length() > 20,
                    ".env.example must not ship a real Stripe secret");
            assertFalse(value.startsWith("pk_test_") && value.length() > 20,
                    ".env.example must not ship a real Stripe public key");
        }
    }
}
