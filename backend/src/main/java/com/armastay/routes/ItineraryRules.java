package com.armastay.routes;

import com.armastay.entity.ItineraryLeg;
import com.armastay.exception.OurException;

import java.time.temporal.ChronoUnit;
import java.util.List;

/** Shape rules of a route: 2-6 legs, 1-7 nights each, numbered 1..n, no gaps or overlaps between legs. */
public final class ItineraryRules {

    public static final int MIN_LEGS = 2;
    public static final int MAX_LEGS = 6;
    public static final int MIN_NIGHTS = 1;
    public static final int MAX_NIGHTS = 7;

    private ItineraryRules() {
    }

    public static void requireValid(List<ItineraryLeg> legs) {
        if (legs == null || legs.size() < MIN_LEGS || legs.size() > MAX_LEGS) {
            throw new OurException("A route has " + MIN_LEGS + " to " + MAX_LEGS + " legs", 400);
        }
        for (int i = 0; i < legs.size(); i++) {
            ItineraryLeg leg = legs.get(i);
            if (leg.getSeq() != i + 1) {
                throw new OurException("Legs must be numbered 1.." + legs.size() + " in travel order", 400);
            }
            if (leg.getRoomId() == null) {
                throw new OurException("Leg " + leg.getSeq() + " has no listing", 400);
            }
            if (leg.getCheckIn() == null || leg.getCheckOut() == null || !leg.getCheckOut().isAfter(leg.getCheckIn())) {
                throw new OurException("Leg " + leg.getSeq() + ": check-out must be after check-in", 400);
            }
            long nights = ChronoUnit.DAYS.between(leg.getCheckIn(), leg.getCheckOut());
            if (nights < MIN_NIGHTS || nights > MAX_NIGHTS) {
                throw new OurException("Leg " + leg.getSeq() + ": " + MIN_NIGHTS + " to " + MAX_NIGHTS + " nights", 400);
            }
            if (i > 0 && !legs.get(i - 1).getCheckOut().equals(leg.getCheckIn())) {
                throw new OurException("Leg " + leg.getSeq() + " must start the day leg " + i + " ends", 400);
            }
        }
    }
}
