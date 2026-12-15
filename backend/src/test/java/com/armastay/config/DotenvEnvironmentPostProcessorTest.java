package com.armastay.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.StandardEnvironment;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DotenvEnvironmentPostProcessorTest {

    @TempDir
    Path tempDir;

    @Test
    void mapsEnvStyleAiKeyToSpringProperty() throws Exception {
        Files.writeString(tempDir.resolve(".env"), "AI_OPENAI_API_KEY=gsk_test_key\n");
        String previous = System.getProperty("user.dir");
        System.setProperty("user.dir", tempDir.toAbsolutePath().toString());
        try {
            StandardEnvironment environment = new StandardEnvironment();
            new DotenvEnvironmentPostProcessor().postProcessEnvironment(environment, new SpringApplication());

            assertEquals("gsk_test_key", environment.getProperty("AI_OPENAI_API_KEY"));
            assertEquals("gsk_test_key", environment.getProperty("ai.openai.api-key"));
        } finally {
            System.setProperty("user.dir", previous);
        }
    }

    @Test
    void loadsEnvFromNestedHotelBookingBackendWhenStartedFromRepoRoot() throws Exception {
        Path backendEnv = tempDir.resolve("Hotel Booking").resolve("backend").resolve(".env");
        Files.createDirectories(backendEnv.getParent());
        Files.writeString(backendEnv, "CLOUDINARY_CLOUD_NAME=demo-cloud\n");
        String previous = System.getProperty("user.dir");
        System.setProperty("user.dir", tempDir.toAbsolutePath().toString());
        try {
            StandardEnvironment environment = new StandardEnvironment();
            new DotenvEnvironmentPostProcessor().postProcessEnvironment(environment, new SpringApplication());
            assertEquals("demo-cloud", environment.getProperty("CLOUDINARY_CLOUD_NAME"));
        } finally {
            System.setProperty("user.dir", previous);
        }
    }
}
