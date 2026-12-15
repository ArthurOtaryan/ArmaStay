package com.armastay.pricing;

import com.armastay.dto.StayRuleFields;
import com.armastay.entity.CancellationPolicy;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;
import com.armastay.exception.OurException;

import java.time.LocalTime;

/**
 * HOTEL vs HOUSE listing fields. Houses do not use Standard/Deluxe as product type.
 */
public final class ListingKindSupport {

    public static final String HOUSE_ROOM_TYPE = "House";

    private ListingKindSupport() {
    }

    public static void applyOnCreate(Room room, PropertyKind kind, String requestedRoomType, StayRuleFields rules) {
        room.setPropertyKind(kind == null ? PropertyKind.HOTEL : kind);
        if (room.getPropertyKind() == PropertyKind.HOUSE) {
            room.setRoomType(HOUSE_ROOM_TYPE);
            overlayHouseRules(room, rules);
            HouseStayRules.applyDefaults(room);
        } else {
            if (requestedRoomType == null || requestedRoomType.isBlank()) {
                throw new OurException("Please provide a room type");
            }
            room.setRoomType(requestedRoomType.trim());
            clearHouseRules(room);
        }
    }

    public static void applyOnUpdate(Room room, PropertyKind kind, String requestedRoomType, StayRuleFields rules) {
        if (kind != null) {
            room.setPropertyKind(kind);
        }
        if (room.getPropertyKind() == PropertyKind.HOUSE) {
            room.setRoomType(HOUSE_ROOM_TYPE);
            overlayHouseRules(room, rules);
            if (room.getMinNights() == null) {
                HouseStayRules.applyDefaults(room);
            }
        } else {
            if (requestedRoomType != null && !requestedRoomType.isBlank()) {
                room.setRoomType(requestedRoomType.trim());
            }
            clearHouseRules(room);
        }
    }

    private static void overlayHouseRules(Room room, StayRuleFields rules) {
        if (rules == null || rules.isBlank()) {
            return;
        }
        LocalTime checkIn = parseTime(rules.checkInTime());
        if (checkIn != null) {
            room.setCheckInTime(checkIn);
        }
        LocalTime checkOut = parseTime(rules.checkOutTime());
        if (checkOut != null) {
            room.setCheckOutTime(checkOut);
        }
        if (rules.minNights() != null) {
            if (rules.minNights() < 1) {
                throw new OurException("Minimum nights must be at least 1");
            }
            room.setMinNights(rules.minNights());
        }
        if (rules.cancellationPolicy() != null && !rules.cancellationPolicy().isBlank()) {
            try {
                room.setCancellationPolicy(CancellationPolicy.fromParam(rules.cancellationPolicy()));
            } catch (IllegalArgumentException exception) {
                throw new OurException(exception.getMessage());
            }
        }
        if (rules.securityDeposit() != null) {
            room.setSecurityDeposit(rules.securityDeposit());
        }
    }

    private static void clearHouseRules(Room room) {
        room.setCheckInTime(null);
        room.setCheckOutTime(null);
        room.setMinNights(null);
        room.setCancellationPolicy(null);
        room.setSecurityDeposit(null);
    }

    private static LocalTime parseTime(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String text = value.trim();
        if (text.length() == 5) {
            text = text + ":00";
        }
        try {
            return LocalTime.parse(text);
        } catch (Exception exception) {
            throw new OurException("Check-in and check-out times must be HH:mm");
        }
    }
}
