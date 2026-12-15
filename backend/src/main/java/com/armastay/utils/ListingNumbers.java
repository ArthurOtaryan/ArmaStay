package com.armastay.utils;

import com.armastay.ai.support.CityAliasResolver;
import com.armastay.exception.OurException;

import java.math.BigDecimal;

/**
 * Checks shared by admin and host listing forms. The database enforces the same rules
 * (V25 CHECK constraints); validating here turns a bad form into a 400 instead of a 500.
 */
public final class ListingNumbers {

    private static final CityAliasResolver CITY_ALIASES = new CityAliasResolver();

    private ListingNumbers() {
    }

    /** roomPrice may be null on update (field left unchanged). */
    public static void require(BigDecimal roomPrice, int maxAdults, int maxChildren) {
        if (roomPrice != null && roomPrice.signum() <= 0) {
            throw new OurException("Room price must be greater than 0", 400);
        }
        if (maxAdults < 1) {
            throw new OurException("A room must allow at least 1 adult", 400);
        }
        if (maxChildren < 0) {
            throw new OurException("Children capacity cannot be negative", 400);
        }
    }

    /** Edit form: checks only the fields the user is changing (null = unchanged). */
    public static void requireChanges(BigDecimal roomPrice, Integer maxAdults, Integer maxChildren) {
        require(roomPrice, maxAdults == null ? 1 : maxAdults, maxChildren == null ? 0 : maxChildren);
    }

    /** "Ереван", "yerevan", "Երևան" are stored as "Yerevan", so a city filter finds every listing. */
    public static String canonicalCity(String city) {
        return city == null ? null : CITY_ALIASES.resolve(city);
    }
}
