package com.armastay.events;

import com.armastay.ai.support.CityAliasResolver;
import com.armastay.entity.Event;
import com.armastay.entity.EventStatus;
import com.armastay.repository.EventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EventFinderTest {

    static final LocalDate TODAY = LocalDate.of(2026, 11, 11);
    private static final ZoneId ZONE = ZoneId.of("Asia/Yerevan");

    private EventRepository repository;
    private EventFinder finder;

    static Event event(long id, String title, String city, LocalDate starts, EventStatus status) {
        Event event = new Event();
        event.setId(id);
        event.setTitle(title);
        event.setCity(city);
        event.setStartsOn(starts);
        event.setEndsOn(starts);
        event.setStatus(status);
        event.setLatitude(40.18);
        event.setLongitude(44.51);
        return event;
    }

    private final Event meladze = event(1, "Valery Meladze Concert", "Yerevan", TODAY.plusDays(10), EventStatus.APPROVED);
    private final Event musicWeek = event(2, "Yerevan Music Week", "Yerevan", TODAY.plusDays(20), EventStatus.APPROVED);
    private final Event jazzGyumri = event(3, "Gyumri Jazz Night", "Gyumri", TODAY.plusDays(5), EventStatus.APPROVED);
    private final Event jazzYerevan = event(4, "Yerevan Jazz Night", "Yerevan", TODAY.plusDays(30), EventStatus.APPROVED);

    @BeforeEach
    void setUp() {
        repository = mock(EventRepository.class);
        when(repository.findActiveFrom(any()))
                .thenReturn(List.of(jazzGyumri, meladze, musicWeek, jazzYerevan));
        finder = new EventFinder(repository, new CityAliasResolver(),
                Clock.fixed(TODAY.atStartOfDay(ZONE).toInstant(), ZONE));
    }

    @Test
    void findsTheEventFromRussianEnglishAndArmenianNames() {
        assertEquals(List.of(meladze), finder.search("концерт Меладзе", null, null, null));
        assertEquals(List.of(musicWeek), finder.search("Yerevan Music Week", null, null, null));
        assertEquals(List.of(meladze), finder.search("Մելաձեի համերգը", null, null, null));
    }

    @Test
    void severalEqualMatchesComeBackForAClarifyingQuestionAndCityNarrowsThem() {
        assertEquals(List.of(jazzGyumri, jazzYerevan), finder.search("jazz night", null, null, null));
        assertEquals(List.of(jazzYerevan), finder.search("jazz night", "Ереван", null, null));
        assertEquals(List.of(jazzGyumri), finder.search("jazz", null, TODAY, TODAY.plusDays(7)));
    }

    @Test
    void unknownNameFindsNothing() {
        assertTrue(finder.search("концерт Металлики", null, null, null).isEmpty());
    }

    @Test
    void onlyApprovedEventsThatAreNotOverCanBeSearchedAround() {
        Event past = event(5, "Old Show", "Yerevan", TODAY.minusDays(3), EventStatus.APPROVED);
        Event pending = event(6, "New Show", "Yerevan", TODAY.plusDays(3), EventStatus.PENDING_REVIEW);
        when(repository.findById(1L)).thenReturn(Optional.of(meladze));
        when(repository.findById(5L)).thenReturn(Optional.of(past));
        when(repository.findById(6L)).thenReturn(Optional.of(pending));

        assertTrue(finder.approvedUpcoming(1L).isPresent());
        assertTrue(finder.approvedUpcoming(5L).isEmpty());
        assertTrue(finder.approvedUpcoming(6L).isEmpty());
    }
}
