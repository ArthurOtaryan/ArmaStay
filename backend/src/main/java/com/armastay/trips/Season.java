package com.armastay.trips;

import java.time.LocalDate;

/** Meteorological seasons of the northern hemisphere: winter is December to February. */
public enum Season {
    WINTER, SPRING, SUMMER, AUTUMN;

    public static Season of(LocalDate date) {
        return switch (date.getMonthValue()) {
            case 12, 1, 2 -> WINTER;
            case 3, 4, 5 -> SPRING;
            case 6, 7, 8 -> SUMMER;
            default -> AUTUMN;
        };
    }
}
