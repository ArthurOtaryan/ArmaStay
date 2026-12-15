package com.armastay.routes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** A route as the guest sees it: status, legs with their listing and booking, why it failed. */
public record ItineraryView(
        Long id,
        String status,
        int adults,
        int children,
        BigDecimal totalPrice,
        LocalDateTime holdExpiresAt,
        String failureReason,
        /** The leg that could not be held, when the failure names one (for "Дом в Дилижане заняли"). */
        Integer failedLegSeq,
        LocalDateTime createdAt,
        List<Leg> legs
) {

    public record Leg(int seq, String place, long roomId, String title, String photoUrl, LocalDate checkIn,
                      LocalDate checkOut, BigDecimal priceTotal, String status, String bookingCode,
                      String cancellationPolicy) {
    }
}
