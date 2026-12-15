package com.armastay.entity;

public enum PropertyKind {
    HOTEL,
    HOUSE;

    public static PropertyKind fromParam(String value) {
        if (value == null || value.isBlank()) {
            return HOTEL;
        }
        return parseRequired(value);
    }

    /**
     * Search filter: blank / ALL means both kinds. Unknown values are rejected.
     */
    public static PropertyKind fromSearchParam(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim().toUpperCase();
        if ("ALL".equals(normalized) || "BOTH".equals(normalized) || "ANY".equals(normalized)) {
            return null;
        }
        if ("ДОМ".equals(normalized) || "ДОМА".equals(normalized) || "КОТТЕДЖ".equals(normalized)) {
            return HOUSE;
        }
        if ("ОТЕЛЬ".equals(normalized) || "НОМЕР".equals(normalized)) {
            return HOTEL;
        }
        return parseRequired(value);
    }

    private static PropertyKind parseRequired(String value) {
        String normalized = value.trim().toUpperCase();
        if ("HOUSE".equals(normalized) || "HOME".equals(normalized) || "HOMES".equals(normalized)) {
            return HOUSE;
        }
        if ("HOTEL".equals(normalized) || "HOTELS".equals(normalized)) {
            return HOTEL;
        }
        throw new IllegalArgumentException("Property kind must be HOTEL or HOUSE");
    }
}
