package com.armastay.utils;

public final class LogPrivacy {

    private LogPrivacy() {
    }

    public static String maskEmail(String email) {
        if (email == null || email.isBlank()) {
            return "[EMAIL_REDACTED]";
        }

        return "[EMAIL_REDACTED]";
    }
}
