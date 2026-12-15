package com.armastay.ai.tools;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.ai.client.AiToolNames;
import com.armastay.ai.intent.SearchIntent;
import com.armastay.ai.support.CityAliasResolver;
import com.armastay.ai.support.StayDateRangeResolver;
import com.armastay.entity.Event;
import com.armastay.entity.EventStatus;
import com.armastay.events.EventFinder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EventChatResponderTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 11);
    private static final ZoneId ZONE = ZoneId.of("Asia/Yerevan");

    private EventFinder finder;
    private AiToolExecutor executor;
    private EventChatResponder responder;

    private final Event concert = event(7, "Valery Meladze Concert", TODAY.plusDays(10));

    private static Event event(long id, String title, LocalDate day) {
        Event event = new Event();
        event.setId(id);
        event.setTitle(title);
        event.setStartsOn(day);
        event.setEndsOn(day);
        event.setCity("Yerevan");
        event.setVenueName("Karen Demirchyan Sports and Concert Complex");
        event.setSourceUrl("https://www.tkt.am/en/meladze/eid/1");
        event.setStatus(EventStatus.APPROVED);
        return event;
    }

    private static SearchIntent intent(String language, String eventQuery) {
        return new SearchIntent(language, null, null, null, eventQuery, null, null, 2, null, null, "HOTEL",
                null, null, null, null, false, false, Set.of());
    }

    @BeforeEach
    void setUp() {
        finder = mock(EventFinder.class);
        executor = mock(AiToolExecutor.class);
        Clock clock = Clock.fixed(TODAY.atStartOfDay(ZONE).toInstant(), ZONE);
        CityAliasResolver aliases = new CityAliasResolver();
        DirectSearchFastPath fastPath = new DirectSearchFastPath(aliases, new StayDateRangeResolver(clock), executor, new ObjectMapper());
        responder = new EventChatResponder(finder, fastPath, aliases);
        when(executor.executeAsJson(eq(AiToolNames.SEARCH_AVAILABLE_ROOMS), anyString())).thenReturn("""
                {"success":true,"data":{"totalCount":1,"rooms":[{"id":12,"hotelName":"Arena Hotel","city":"Yerevan",
                 "roomPrice":90,"distanceKm":0.8,"pagePath":"/room-details-book/12"}]}}
                """);
    }

    @Test
    void oneEvent_searchesAroundTheVenueForItsDaysAndShowsEventSourceAndDistance() {
        when(finder.search("концерт Меладзе", null, null, null)).thenReturn(List.of(concert));

        String reply = responder.answer("еду на концерт Меладзе, найди отель на двоих рядом", intent("RU", "концерт Меладзе"))
                .orElseThrow().reply();

        ArgumentCaptor<String> arguments = ArgumentCaptor.forClass(String.class);
        verify(executor).executeAsJson(eq(AiToolNames.SEARCH_AVAILABLE_ROOMS), arguments.capture());
        assertTrue(arguments.getValue().contains("\"nearEventId\":7"), arguments.getValue());
        assertTrue(arguments.getValue().contains("\"checkInDate\":\"" + TODAY.plusDays(10) + "\""));
        assertTrue(arguments.getValue().contains("\"checkOutDate\":\"" + TODAY.plusDays(11) + "\""), "check-out = day after the event");
        assertTrue(arguments.getValue().contains("\"minMaxAdults\":2"));
        assertTrue(reply.startsWith("Событие: «Valery Meladze Concert»"), reply);
        assertTrue(reply.contains("Karen Demirchyan Sports and Concert Complex"));
        assertTrue(reply.contains("https://www.tkt.am/en/meladze/eid/1"));
        assertTrue(reply.contains("Arena Hotel"));
        assertTrue(reply.contains("0.8 км"), "distance to the venue: " + reply);
    }

    @Test
    void englishAndArmenianRepliesNameTheEventToo() {
        when(finder.search(anyString(), any(), any(), any())).thenReturn(List.of(concert));

        assertTrue(responder.answer("going to the Meladze concert, need a hotel", intent("EN", "Meladze concert"))
                .orElseThrow().reply().startsWith("Event: “Valery Meladze Concert”"));
        assertTrue(responder.answer("Մելաձեի համերգին եմ գնում, հյուրանոց եմ ուզում", intent("HY", "Մելաձեի համերգ"))
                .orElseThrow().reply().startsWith("Միջոցառում՝ «Valery Meladze Concert»"));
    }

    @Test
    void severalEvents_askWhichOneWithoutSearchingRooms() {
        when(finder.search("jazz", null, null, null)).thenReturn(List.of(
                event(1, "Gyumri Jazz Night", TODAY.plusDays(3)), event(2, "Yerevan Jazz Night", TODAY.plusDays(9))));

        DirectSearchFastPath.FastSearchAnswer answer = responder.answer("I'm going to the jazz night", intent("EN", "jazz")).orElseThrow();

        assertTrue(answer.reply().startsWith("Several events match"));
        assertTrue(answer.reply().contains("Gyumri Jazz Night") && answer.reply().contains("Yerevan Jazz Night"));
        assertNull(answer.arguments(), "nothing is saved as a search");
        verify(executor, never()).executeAsJson(anyString(), anyString());
    }

    @Test
    void noMatchOrAPastEvent_isSaidHonestlyWithAnOrdinarySearchOffered() {
        when(finder.search(anyString(), any(), any(), any())).thenReturn(List.of());

        String reply = responder.answer("еду на концерт Металлики", intent("RU", "концерт Металлики")).orElseThrow().reply();

        assertEquals(EventChatResponder.notFound(com.armastay.ai.support.QueryLanguage.RU, "концерт Металлики"), reply);
        assertTrue(reply.contains("обычным поиском"));
        verify(executor, never()).executeAsJson(anyString(), anyString());
    }
}
