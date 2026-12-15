package com.armastay.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RecaptchaConfig {
    
    @Value("${recaptcha.secret.key}")
    private String secretKey;
    
    @Value("${recaptcha.site.key}")
    private String siteKey;

    /** Comma-separated hostnames Google must report for a token; empty = not checked (local dev). */
    @Value("${recaptcha.allowed-hostnames:}")
    private String allowedHostnames;
    
    public String getSecretKey() {
        return secretKey;
    }
    
    public String getSiteKey() {
        return siteKey;
    }

    public java.util.List<String> getAllowedHostnames() {
        if (allowedHostnames == null || allowedHostnames.isBlank()) {
            return java.util.List.of();
        }
        return java.util.Arrays.stream(allowedHostnames.split(","))
                .map(String::trim)
                .filter(host -> !host.isEmpty())
                .toList();
    }
} 