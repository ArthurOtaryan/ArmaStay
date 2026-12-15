package com.armastay.trips;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * "11 дней в Армении с 5 июня, люблю природу и монастыри, нас двое, до 1200$" as fields. Places, nights per place and
 * the order are not here: {@link TripSuggester} chooses them.
 *
 * @param nights        nights of the whole trip ("11 дней" = 10 nights: the guest leaves on the last day)
 * @param maxDriveHours longest drive between two stops, hours (default {@value #DEFAULT_DRIVE_HOURS})
 * @param startTown     where the trip begins and {@code finishTown} where it ends (canonical towns, default Yerevan)
 * @param language      RU, EN or HY — the language of the answer
 */
public record TripRequest(
        LocalDate startDate,
        Integer nights,
        Integer adults,
        Integer children,
        Set<TripInterest> interests,
        Pace pace,
        Double maxDriveHours,
        BigDecimal budgetTotalMax,
        String startTown,
        String finishTown,
        String language
) {

    public static final double DEFAULT_DRIVE_HOURS = 3.0;
    public static final String DEFAULT_TOWN = "Yerevan";
    public static final int MIN_TRIP_NIGHTS = 2;
    public static final int MAX_TRIP_NIGHTS = 30;

    /** CALM: at least two nights at every stop; ACTIVE / NORMAL: as the places allow. */
    public enum Pace { CALM, NORMAL, ACTIVE }

    public Set<TripInterest> interestsOrEmpty() {
        return interests == null ? Set.of() : interests;
    }

    public Pace paceOrNormal() {
        return pace == null ? Pace.NORMAL : pace;
    }

    public double driveHoursOrDefault() {
        return maxDriveHours == null || maxDriveHours <= 0 ? DEFAULT_DRIVE_HOURS : maxDriveHours;
    }

    public int adultsOrOne() {
        return adults == null || adults < 1 ? 1 : adults;
    }

    public int childrenOrZero() {
        return children == null || children < 0 ? 0 : children;
    }

    public String startOrDefault() {
        return startTown == null || startTown.isBlank() ? DEFAULT_TOWN : startTown;
    }

    public String finishOrDefault() {
        return finishTown == null || finishTown.isBlank() ? startOrDefault() : finishTown;
    }

    public String languageOrRu() {
        return language == null ? "RU" : language;
    }

    public TripRequest withNights(Integer value) {
        return new TripRequest(startDate, value, adults, children, interests, pace, maxDriveHours, budgetTotalMax,
                startTown, finishTown, language);
    }

    public TripRequest withStartDate(LocalDate value) {
        return new TripRequest(value, nights, adults, children, interests, pace, maxDriveHours, budgetTotalMax,
                startTown, finishTown, language);
    }

    /** Machine-readable problems (empty = ready to suggest): codes the UI and the chat translate. */
    public List<String> problems(LocalDate today) {
        List<String> problems = new ArrayList<>();
        if (startDate == null) {
            problems.add("start_date_missing");
        } else if (startDate.isBefore(today)) {
            problems.add("start_date_past");
        }
        if (nights == null) {
            problems.add("nights_missing");
        } else if (nights < MIN_TRIP_NIGHTS || nights > MAX_TRIP_NIGHTS) {
            problems.add("nights_invalid");
        }
        if (adults != null && (adults < 1 || adults > 16)) {
            problems.add("adults_invalid");
        }
        if (children != null && (children < 0 || children > 10)) {
            problems.add("children_invalid");
        }
        if (maxDriveHours != null && (maxDriveHours < 0.5 || maxDriveHours > 10)) {
            problems.add("drive_hours_invalid");
        }
        if (budgetTotalMax != null && budgetTotalMax.signum() <= 0) {
            problems.add("budget_invalid");
        }
        return problems;
    }
}
