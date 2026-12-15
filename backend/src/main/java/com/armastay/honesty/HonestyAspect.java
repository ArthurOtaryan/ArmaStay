package com.armastay.honesty;

import java.util.Locale;
import java.util.Optional;

/**
 * What a listing can promise and what a review can confirm or contradict. The list is fixed on purpose:
 * the model must pick one of these, so promises and reviews can be matched without the model deciding.
 */
public enum HonestyAspect {
    NOISE("Quiet / noise", "Тишина / шум", "Լռություն / աղմուկ"),
    CLEANLINESS("Cleanliness", "Чистота", "Մաքրություն"),
    WIFI("Wi-Fi", "Wi-Fi", "Wi-Fi"),
    LOCATION("Location and distances", "Расположение и расстояния", "Դիրք և հեռավորություններ"),
    VIEW("View", "Вид", "Տեսարան"),
    HEATING_COOLING("Heating / air conditioning", "Отопление / кондиционер", "Ջեռուցում / օդորակիչ"),
    PARKING("Parking", "Парковка", "Կայանատեղի"),
    KITCHEN_EQUIPMENT("Kitchen and equipment", "Кухня и оснащение", "Խոհանոց և սարքավորումներ"),
    SPACE_CAPACITY("Size and capacity", "Размер и вместимость", "Չափ և տարողություն"),
    BEDS_COMFORT("Beds and comfort", "Кровати и удобство", "Մահճակալներ և հարմարավետություն"),
    HOST_COMMUNICATION("Host communication", "Общение с хозяином", "Շփում տանտիրոջ հետ"),
    PHOTOS_MATCH("Matches the photos", "Соответствие фото", "Համապատասխանություն լուսանկարներին"),
    BREAKFAST_FOOD("Breakfast and food", "Завтрак и еда", "Նախաճաշ և սնունդ"),
    CHECK_IN("Check-in", "Заселение", "Գրանցում / մուտք");

    private final String english;
    private final String russian;
    private final String armenian;

    HonestyAspect(String english, String russian, String armenian) {
        this.english = english;
        this.russian = russian;
        this.armenian = armenian;
    }

    /** Name in the interface language: en (default), ru or hy. */
    public String label(String lang) {
        String key = lang == null ? "en" : lang.trim().toLowerCase(Locale.ROOT);
        return switch (key) {
            case "ru" -> russian;
            case "hy" -> armenian;
            default -> english;
        };
    }

    /**
     * "NOISE, wifi" for a search filter: upper or lower case, no repeats, blank = none.
     * @throws IllegalArgumentException for a value that is not on the list (a condition is never silently dropped)
     */
    public static java.util.List<HonestyAspect> parseList(String raw) {
        if (raw == null || raw.isBlank()) {
            return java.util.List.of();
        }
        java.util.Set<HonestyAspect> aspects = new java.util.LinkedHashSet<>();
        for (String item : raw.split(",")) {
            if (!item.isBlank()) {
                aspects.add(parse(item).orElseThrow(() -> new IllegalArgumentException("Unknown aspect: " + item.trim()
                        + ". Allowed values: " + java.util.Arrays.toString(values()))));
            }
        }
        return java.util.List.copyOf(aspects);
    }

    /** The aspect for a model or request value ("noise", " WIFI "), or empty when it is not on the list. */
    public static Optional<HonestyAspect> parse(String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(valueOf(value.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_')));
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }
    }
}
