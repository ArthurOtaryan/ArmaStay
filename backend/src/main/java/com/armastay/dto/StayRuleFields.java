package com.armastay.dto;

import java.math.BigDecimal;

public record StayRuleFields(
        String checkInTime,
        String checkOutTime,
        Integer minNights,
        String cancellationPolicy,
        BigDecimal securityDeposit
) {
    public static StayRuleFields none() {
        return new StayRuleFields(null, null, null, null, null);
    }

    public boolean isBlank() {
        return (checkInTime == null || checkInTime.isBlank())
                && (checkOutTime == null || checkOutTime.isBlank())
                && minNights == null
                && (cancellationPolicy == null || cancellationPolicy.isBlank())
                && securityDeposit == null;
    }
}
