package com.armastay.trips;

import java.util.Locale;

/** A text in the three interface languages. */
public record TripText(String en, String ru, String hy) {

    /** ru, hy, anything else English. */
    public String get(String lang) {
        String key = lang == null ? "en" : lang.trim().toLowerCase(Locale.ROOT);
        return switch (key) {
            case "ru" -> ru;
            case "hy" -> hy;
            default -> en;
        };
    }
}
