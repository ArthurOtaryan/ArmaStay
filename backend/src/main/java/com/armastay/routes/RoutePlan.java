package com.armastay.routes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Planner answer: up to three variants, or what is missing and what to try instead. */
public record RoutePlan(
        List<Variant> variants,
        List<String> problems,
        List<MissingLeg> missing,
        boolean overBudget,
        Weights weights
) {

    public record Variant(
            int rank,
            List<LegChoice> legs,
            BigDecimal totalPrice,
            Double averageRating,
            double extraKm,
            double cost,
            /** Codes the UI turns into a sentence: best_balance, cheapest, top_rated, no_detours, within_budget… */
            List<String> reasons
    ) {
    }

    public record LegChoice(
            int seq,
            String place,
            LocalDate checkIn,
            LocalDate checkOut,
            int nights,
            long roomId,
            String title,
            String propertyKind,
            String roomType,
            String photoUrl,
            double latitude,
            double longitude,
            BigDecimal price,
            Double rating,
            Long reviewCount,
            Double kmFromPrevious
    ) {
    }

    /** A leg with no free listing: nearby towns that have one, and whole-route shifts (days) that work. */
    public record MissingLeg(int seq, String place, LocalDate checkIn, LocalDate checkOut,
                             List<String> nearbyTowns, List<Integer> shiftDays) {
    }

    public record Weights(double lambdaRating, double lambdaMove, int candidatesPerLeg) {
    }
}
