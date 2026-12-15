package com.armastay.entity;

import java.util.Locale;
import java.util.Map;

/**
 * Armenia stay intents used in search and AI. Derived from city, not a GeoJSON layer.
 */
public enum StayTag {
    LAKE,
    SKI,
    SPA,
    WINE,
    MONASTERY,
    CITY;

    private static final Map<String, StayTag> ALIASES = Map.ofEntries(
            Map.entry("lake", LAKE),
            Map.entry("озеро", LAKE),
            Map.entry("у озера", LAKE),
            Map.entry("լիճ", LAKE),
            Map.entry("լճի մոտ", LAKE),
            Map.entry("sevan", LAKE),
            Map.entry("севан", LAKE),
            Map.entry("սևան", LAKE),
            Map.entry("ski", SKI),
            Map.entry("skiing", SKI),
            Map.entry("лыжи", SKI),
            Map.entry("на лыжи", SKI),
            Map.entry("դահուկ", SKI),
            Map.entry("լեռնադահուկ", SKI),
            Map.entry("tsaghkadzor", SKI),
            Map.entry("цахкадзор", SKI),
            Map.entry("ծաղկաձոր", SKI),
            Map.entry("spa", SPA),
            Map.entry("джермук", SPA),
            Map.entry("jermuk", SPA),
            Map.entry("ջերմուկ", SPA),
            Map.entry("минеральные", SPA),
            Map.entry("wine", WINE),
            Map.entry("вино", WINE),
            Map.entry("вини", WINE),
            Map.entry("գինի", WINE),
            Map.entry("areni", WINE),
            Map.entry("арени", WINE),
            Map.entry("monastery", MONASTERY),
            Map.entry("монастырь", MONASTERY),
            Map.entry("վանք", MONASTERY),
            Map.entry("tatev", MONASTERY),
            Map.entry("татев", MONASTERY),
            Map.entry("տաթև", MONASTERY),
            Map.entry("city", CITY),
            Map.entry("город", CITY),
            Map.entry("քաղաք", CITY)
    );

    public static StayTag fromParam(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        try {
            return StayTag.valueOf(trimmed.toUpperCase(Locale.ROOT).replace('-', '_'));
        } catch (IllegalArgumentException ignored) {
            StayTag aliased = ALIASES.get(trimmed.toLowerCase(Locale.ROOT));
            if (aliased != null) {
                return aliased;
            }
            throw new IllegalArgumentException(
                    "stayTag must be LAKE, SKI, SPA, WINE, MONASTERY, or CITY");
        }
    }
}
