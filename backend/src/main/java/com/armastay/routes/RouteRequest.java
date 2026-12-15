package com.armastay.routes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * What the guest wants: a start date, guests, the places in travel order with nights, an optional total budget and
 * preferences. Comes from the form or from {@link RouteIntentExtractor} (then the guest checks it before planning).
 */
public record RouteRequest(
        LocalDate startDate,
        Integer adults,
        Integer children,
        List<Leg> legs,
        BigDecimal budgetTotalMax,
        Preferences preferences
) {

    /** One stop: a canonical town name (as in CityGeoCatalog) and the nights there. */
    public record Leg(String place, Integer nights) {
    }

    /** propertyKind HOTEL or HOUSE (null = any), minRating 1-5 (null = any). */
    public record Preferences(String propertyKind, Double minRating) {
    }

    public int adultsOrOne() {
        return adults == null || adults < 1 ? 1 : adults;
    }

    public int childrenOrZero() {
        return children == null || children < 0 ? 0 : children;
    }

    public int totalNights() {
        return legs == null ? 0 : legs.stream().mapToInt(leg -> leg.nights() == null ? 0 : leg.nights()).sum();
    }

    /** Machine-readable problems (empty = ready to plan): field codes the UI translates. */
    public List<String> problems(LocalDate today) {
        List<String> problems = new ArrayList<>();
        if (startDate == null) {
            problems.add("start_date_missing");
        } else if (startDate.isBefore(today)) {
            problems.add("start_date_past");
        }
        if (adults == null || adults < 1 || adults > 16) {
            problems.add("adults_invalid");
        }
        if (children != null && (children < 0 || children > 10)) {
            problems.add("children_invalid");
        }
        if (legs == null || legs.size() < ItineraryRules.MIN_LEGS || legs.size() > ItineraryRules.MAX_LEGS) {
            problems.add("legs_count");
        } else {
            for (int i = 0; i < legs.size(); i++) {
                Leg leg = legs.get(i);
                if (leg.place() == null || leg.place().isBlank()) {
                    problems.add("leg_" + (i + 1) + "_place_missing");
                }
                if (leg.nights() == null || leg.nights() < ItineraryRules.MIN_NIGHTS || leg.nights() > ItineraryRules.MAX_NIGHTS) {
                    problems.add("leg_" + (i + 1) + "_nights_invalid");
                }
            }
        }
        if (budgetTotalMax != null && budgetTotalMax.signum() <= 0) {
            problems.add("budget_invalid");
        }
        if (preferences != null && preferences.minRating() != null
                && (preferences.minRating() < 1 || preferences.minRating() > 5)) {
            problems.add("min_rating_invalid");
        }
        return problems;
    }
}
