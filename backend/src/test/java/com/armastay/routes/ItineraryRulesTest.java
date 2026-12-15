package com.armastay.routes;

import com.armastay.entity.ItineraryLeg;
import com.armastay.exception.OurException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItineraryRulesTest {

    private static final LocalDate START = LocalDate.of(2027, 5, 10);

    private static ItineraryLeg leg(int seq, LocalDate in, int nights) {
        ItineraryLeg leg = new ItineraryLeg();
        leg.setSeq(seq);
        leg.setPlace("Town " + seq);
        leg.setRoomId((long) seq);
        leg.setCheckIn(in);
        leg.setCheckOut(in.plusDays(nights));
        leg.setPriceTotal(BigDecimal.TEN);
        return leg;
    }

    private static List<ItineraryLeg> chain(int... nights) {
        List<ItineraryLeg> legs = new ArrayList<>();
        LocalDate day = START;
        for (int i = 0; i < nights.length; i++) {
            legs.add(leg(i + 1, day, nights[i]));
            day = day.plusDays(nights[i]);
        }
        return legs;
    }

    @Test
    void contiguousChainIsValid() {
        assertDoesNotThrow(() -> ItineraryRules.requireValid(chain(2, 2, 1)));
        assertDoesNotThrow(() -> ItineraryRules.requireValid(chain(1, 7)));
        assertDoesNotThrow(() -> ItineraryRules.requireValid(chain(1, 1, 1, 1, 1, 1)));
    }

    @Test
    void gapOrOverlapBetweenLegsIsRejected() {
        List<ItineraryLeg> gap = chain(2, 2);
        gap.get(1).setCheckIn(START.plusDays(3));
        gap.get(1).setCheckOut(START.plusDays(5));
        OurException gapError = assertThrows(OurException.class, () -> ItineraryRules.requireValid(gap));
        assertTrue(gapError.getMessage().contains("Leg 2"));

        List<ItineraryLeg> overlap = chain(2, 2);
        overlap.get(1).setCheckIn(START.plusDays(1));
        assertThrows(OurException.class, () -> ItineraryRules.requireValid(overlap));
    }

    @Test
    void legCountAndNightsAreBounded() {
        assertThrows(OurException.class, () -> ItineraryRules.requireValid(chain(3)), "one leg is not a route");
        assertThrows(OurException.class, () -> ItineraryRules.requireValid(chain(1, 1, 1, 1, 1, 1, 1)), "seven legs");
        assertThrows(OurException.class, () -> ItineraryRules.requireValid(chain(8, 1)), "eight nights");
        assertThrows(OurException.class, () -> ItineraryRules.requireValid(null));
    }

    @Test
    void numberingAndListingAreRequired() {
        List<ItineraryLeg> swapped = chain(2, 2);
        swapped.get(0).setSeq(2);
        swapped.get(1).setSeq(1);
        assertThrows(OurException.class, () -> ItineraryRules.requireValid(swapped));

        List<ItineraryLeg> noRoom = chain(2, 2);
        noRoom.get(1).setRoomId(null);
        assertThrows(OurException.class, () -> ItineraryRules.requireValid(noRoom));
    }
}
