package com.armastay.entity;

import java.util.Locale;
import java.util.Map;

/**
 * Why a host closed nights. Not a booking and not occupancy revenue.
 */
public enum StayBlockReason {
    RENOVATION,
    MAINTENANCE,
    PERSONAL,
    OTHER;

    private static final Map<String, StayBlockReason> ALIASES = Map.ofEntries(
            Map.entry("renovation", RENOVATION),
            Map.entry("ремонт", RENOVATION),
            Map.entry("капитальный ремонт", RENOVATION),
            Map.entry("վերանորոգում", RENOVATION),
            Map.entry("maintenance", MAINTENANCE),
            Map.entry("обслуживание", MAINTENANCE),
            Map.entry("սպասարկում", MAINTENANCE),
            Map.entry("personal", PERSONAL),
            Map.entry("личное", PERSONAL),
            Map.entry("անձնական", PERSONAL),
            Map.entry("other", OTHER),
            Map.entry("другое", OTHER),
            Map.entry("այլ", OTHER)
    );

    public static StayBlockReason fromParam(String raw) {
        if (raw == null || raw.isBlank()) {
            return RENOVATION;
        }
        String trimmed = raw.trim();
        try {
            return StayBlockReason.valueOf(trimmed.toUpperCase(Locale.ROOT).replace('-', '_'));
        } catch (IllegalArgumentException ignored) {
            StayBlockReason aliased = ALIASES.get(trimmed.toLowerCase(Locale.ROOT));
            if (aliased != null) {
                return aliased;
            }
            throw new IllegalArgumentException("reason must be RENOVATION, MAINTENANCE, PERSONAL, or OTHER");
        }
    }
}
