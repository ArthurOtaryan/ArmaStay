package com.armastay.utils;

import com.armastay.exception.OurException;

/**
 * Number of rooms in a CIS-style apartment listing (однокомнатная … четырёхкомнатная).
 * Distinct from {@code roomType} (Standard / Deluxe / Suite).
 */
public final class ApartmentRooms {

    public static final int MIN = 1;
    public static final int MAX = 4;
    public static final int DEFAULT = 1;

    private ApartmentRooms() {
    }

    public static int requireValid(Integer value) {
        if (value == null || value < MIN || value > MAX) {
            throw new OurException("apartmentRooms must be between 1 and 4");
        }
        return value;
    }

    public static int requireValidOrDefault(Integer value) {
        if (value == null) {
            return DEFAULT;
        }
        return requireValid(value);
    }

    public static Integer optionalValid(Integer value) {
        if (value == null) {
            return null;
        }
        return requireValid(value);
    }
}
