package com.armastay.routes;

import com.armastay.ai.support.CityAliasResolver;
import com.armastay.ai.tools.DirectSearchFastPath;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RouteChatResponderTest {

    private static final LocalDate START = LocalDate.now().plusMonths(5).withDayOfMonth(10);
    private final RouteIntentExtractor extractor = mock(RouteIntentExtractor.class);
    private final RoutePlanner planner = mock(RoutePlanner.class);
    private final RouteChatResponder responder = new RouteChatResponder(new CityAliasResolver(), extractor, planner, true);

    private static RouteRequest request() {
        return new RouteRequest(START, 3, 0, List.of(new RouteRequest.Leg("Yerevan", 2), new RouteRequest.Leg("Dilijan", 2),
                new RouteRequest.Leg("Sevan", 1)), new BigDecimal("500"), null);
    }

    private static RoutePlan.LegChoice leg(int seq, String place, String title, long roomId, String price) {
        return new RoutePlan.LegChoice(seq, place, START, START.plusDays(2), 2, roomId, title, "HOUSE", "House", null,
                40.0, 44.5, new BigDecimal(price), 4.5, 3L, null);
    }

    @Test
    void recognisesTripsAndLeavesOrdinarySearchesAlone() {
        assertTrue(responder.looksLikeRoute("5 օր մայիսի 10-ից՝ Երևան 2 գիշեր, Դիլիջան 2, Սևան 1, 3 հոգի, մինչև 500$"));
        assertTrue(responder.looksLikeRoute("5 дней с 10 мая: Ереван 2 ночи, потом Дилижан 2, потом Севан"));
        assertTrue(responder.looksLikeRoute("Yerevan 2 nights then Gyumri 3 nights from June 3"));
        assertFalse(responder.looksLikeRoute("Найди дом в Ереване на двоих"), "one town is a search");
        assertFalse(responder.looksLikeRoute("Ереван или Гюмри — где дешевле?"), "two towns without a trip word");
        assertFalse(new RouteChatResponder(new CityAliasResolver(), extractor, planner, false)
                .looksLikeRoute("Ереван 2 ночи, потом Дилижан 2"), "switched off");
    }

    @Test
    void answersWithTheTotalTheThreeStaysAndALinkToTheMap() {
        when(extractor.extract(anyString())).thenReturn(Optional.of(new RouteIntentExtractor.RouteDraft(request(), List.of(), "HY")));
        RoutePlan.Variant best = new RoutePlan.Variant(1, List.of(leg(1, "Yerevan", "Saryan Balcony Flat", 11, "180.00"),
                leg(2, "Dilijan", "Pine Forest Cabin", 12, "160.00"), leg(3, "Sevan", "Yasaman Sevan", 13, "70.00")),
                new BigDecimal("410.00"), 4.5, 0, 450, List.of("best_balance"));
        when(planner.plan(any())).thenReturn(new RoutePlan(List.of(best), List.of(), List.of(), false, null));

        String reply = responder.answer("5 օր մայիսի 10-ից՝ Երևան 2 գիշեր, Դիլիջան 2, Սևան 1, 3 հոգի, մինչև 500$")
                .map(DirectSearchFastPath.FastSearchAnswer::reply).orElseThrow();
        assertTrue(reply.contains("410 USD"), reply);
        assertTrue(reply.contains("(/room-details-book/11)") && reply.contains("(/room-details-book/12)")
                && reply.contains("(/room-details-book/13)"), reply);
        assertTrue(reply.contains("[Բացել երթուղին քարտեզի վրա](/route?start=" + START), reply);
        assertTrue(reply.contains("legs=Yerevan:2,Dilijan:2,Sevan:1") && reply.contains("budget=500") && reply.contains("adults=3"), reply);
    }

    @Test
    void aFullyBookedStopIsNamedWithNearbyTowns() {
        when(extractor.extract(anyString())).thenReturn(Optional.of(new RouteIntentExtractor.RouteDraft(request(), List.of(), "RU")));
        when(planner.plan(any())).thenReturn(new RoutePlan(List.of(), List.of(),
                List.of(new RoutePlan.MissingLeg(2, "Dilijan", START.plusDays(2), START.plusDays(4), List.of("Ijevan"), List.of(1))),
                false, null));
        String reply = responder.answer("Ереван 2 ночи, потом Дилижан 2, потом Севан 1, нас трое").orElseThrow().reply();
        assertTrue(reply.contains("остановке 2"), reply);
        assertTrue(reply.contains("Иджеван"), reply);
        assertTrue(reply.contains("Открыть маршрут на карте"), reply);
    }

    @Test
    void withoutAProviderTheOrdinaryChatAnswers() {
        when(extractor.extract(anyString())).thenReturn(Optional.empty());
        assertEquals(Optional.empty(), responder.answer("Ереван 2 ночи, потом Дилижан 2"));
        verify(planner, never()).plan(any());
    }

    @Test
    void linkCarriesEverythingThePlannerNeeds() {
        RouteRequest request = new RouteRequest(START, 2, 1, List.of(new RouteRequest.Leg("Yerevan", 3),
                new RouteRequest.Leg("Goris", 2)), null, new RouteRequest.Preferences("HOUSE", null));
        assertEquals("/route?start=" + START + "&adults=2&children=1&legs=Yerevan:3,Goris:2&kind=HOUSE",
                RouteChatResponder.link(request));
    }
}
