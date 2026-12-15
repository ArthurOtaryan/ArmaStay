package com.armastay.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class DotenvEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    private static final Logger log = LoggerFactory.getLogger(DotenvEnvironmentPostProcessor.class);
    private static final String PROPERTY_SOURCE_NAME = "dotenvFile";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        Path envFile = findEnvFile();
        if (envFile == null) {
            log.warn("No backend .env file found. Set DB_PASSWORD and other secrets as environment variables, "
                    + "or copy backend/.env.example to backend/.env");
            return;
        }

        Map<String, Object> values = parseDotenv(envFile);
        if (values.isEmpty()) {
            return;
        }

        Map<String, Object> toLoad = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            String current = environment.getProperty(entry.getKey());
            if (current == null || current.isBlank()) {
                toLoad.put(entry.getKey(), entry.getValue());
            }
        }

        if (toLoad.isEmpty()) {
            return;
        }

        SystemEnvironmentPropertySource propertySource =
                new SystemEnvironmentPropertySource(PROPERTY_SOURCE_NAME, toLoad);
        environment.getPropertySources().addFirst(propertySource);
        log.info("Loaded {} variables from {}", toLoad.size(), envFile.toAbsolutePath());
    }

    Path findEnvFile() {
        List<Path> candidates = new ArrayList<>();
        addSearchRoots(candidates, Path.of(System.getProperty("user.dir", ".")).toAbsolutePath().normalize());
        addSearchRoots(candidates, classesDirectory());

        for (Path candidate : candidates) {
            if (candidate != null && Files.exists(candidate) && !Files.isDirectory(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    private void addSearchRoots(List<Path> candidates, Path start) {
        if (start == null) {
            return;
        }
        Path current = start;
        for (int depth = 0; depth < 6 && current != null; depth++) {
            candidates.add(current.resolve(".env"));
            candidates.add(current.resolve("backend").resolve(".env"));
            candidates.add(current.resolve("Hotel Booking").resolve("backend").resolve(".env"));
            current = current.getParent();
        }
    }

    private Path classesDirectory() {
        try {
            var codeSource = DotenvEnvironmentPostProcessor.class.getProtectionDomain().getCodeSource();
            if (codeSource == null || codeSource.getLocation() == null) {
                return null;
            }
            Path location = Path.of(codeSource.getLocation().toURI()).toAbsolutePath().normalize();
            if (location.toString().endsWith(".jar") && location.getParent() != null) {
                return location.getParent();
            }
            return location;
        } catch (Exception exception) {
            return null;
        }
    }

    private Map<String, Object> parseDotenv(Path envFile) {
        Map<String, Object> values = new LinkedHashMap<>();
        try {
            for (String rawLine : Files.readAllLines(envFile, StandardCharsets.UTF_8)) {
                String line = rawLine.trim();
                if (line.isEmpty() || line.startsWith("#") || !line.contains("=")) {
                    continue;
                }
                int separator = line.indexOf('=');
                String key = line.substring(0, separator).trim();
                String value = line.substring(separator + 1).trim();
                if (value.length() >= 2 && ((value.startsWith("\"") && value.endsWith("\""))
                        || (value.startsWith("'") && value.endsWith("'")))) {
                    value = value.substring(1, value.length() - 1);
                }
                if (!key.isEmpty()) {
                    values.put(key, value);
                }
            }
        } catch (IOException exception) {
            log.warn("Failed to read {}: {}", envFile, exception.getMessage());
        }
        return values;
    }

    @Override
    public int getOrder() {
        return ConfigDataEnvironmentPostProcessor.ORDER - 1;
    }
}
