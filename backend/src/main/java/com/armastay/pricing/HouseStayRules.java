package com.armastay.pricing;

import com.armastay.ai.support.StayBudgetCalculator;
import com.armastay.entity.CancellationPolicy;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * House listing rules. Hotel rooms keep these fields null and skip the checks.
 */
public final class HouseStayRules {

    public static final int DEFAULT_MIN_NIGHTS = 3;
    public static final LocalTime DEFAULT_CHECK_IN = LocalTime.of(15, 0);
    public static final LocalTime DEFAULT_CHECK_OUT = LocalTime.of(11, 0);
    public static final CancellationPolicy DEFAULT_CANCELLATION = CancellationPolicy.FLEXIBLE;
    public static final BigDecimal DEFAULT_DEPOSIT = new BigDecimal("50.00");

    private HouseStayRules() {
    }

    public static void applyDefaults(Room room) {
        if (room == null || room.getPropertyKind() != PropertyKind.HOUSE) {
            return;
        }
        if (room.getCheckInTime() == null) {
            room.setCheckInTime(DEFAULT_CHECK_IN);
        }
        if (room.getCheckOutTime() == null) {
            room.setCheckOutTime(DEFAULT_CHECK_OUT);
        }
        if (room.getMinNights() == null) {
            room.setMinNights(DEFAULT_MIN_NIGHTS);
        }
        if (room.getCancellationPolicy() == null) {
            room.setCancellationPolicy(DEFAULT_CANCELLATION);
        }
        if (room.getSecurityDeposit() == null) {
            room.setSecurityDeposit(DEFAULT_DEPOSIT);
        }
    }

    public static String violationMessage(Room room, LocalDate checkIn, LocalDate checkOut) {
        if (room == null || room.getPropertyKind() != PropertyKind.HOUSE) {
            return null;
        }
        Integer minNights = room.getMinNights();
        if (minNights == null || minNights < 1) {
            return null;
        }
        long nights = StayBudgetCalculator.nights(checkIn, checkOut);
        if (nights < minNights) {
            return "Stay must be at least " + minNights + " nights for this house";
        }
        return null;
    }
}
