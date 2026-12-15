package com.armastay.service;

import com.armastay.entity.Event;
import com.armastay.entity.EventStatus;
import com.armastay.events.EventCancelledEvent;
import com.armastay.events.EventRescheduledEvent;
import com.armastay.repository.EventRepository;
import com.armastay.service.implementations.EventService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** EVP-1: only an admin cancels or reschedules; reasons are required; approve/reject cannot undo it; bookings are told. */
class EventStatusChangeTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 25);
    private static final ZoneId ZONE = ZoneId.of("Asia/Yerevan");

    private EventRepository repository;
    private ApplicationEventPublisher publisher;
    private EventService service;
    private Event event;

    @BeforeEach
    void setUp() {
        repository = mock(EventRepository.class);
        publisher = mock(ApplicationEventPublisher.class);
        service = new EventService(repository, null, null, null, null,
                Clock.fixed(TODAY.atStartOfDay(ZONE).toInstant(), ZONE), publisher);
        event = new Event();
        event.setId(7L);
        event.setTitle("Rock Night");
        event.setTitleNormalized("rock night");
        event.setStartsOn(TODAY.plusDays(10));
        event.setEndsOn(TODAY.plusDays(11));
        event.setCity("Yerevan");
        event.setStatus(EventStatus.APPROVED);
        when(repository.findById(7L)).thenReturn(Optional.of(event));
        when(repository.save(any(Event.class))).thenAnswer(call -> call.getArgument(0));
        when(repository.findByTitleNormalizedAndStartsOnAndCity(anyString(), any(), anyString())).thenReturn(Optional.empty());
    }

    @Test
    void cancelNeedsAReasonAndAnActiveEventAndTellsBookings() {
        assertEquals(400, service.cancelEvent(7L, 1L, "  ").getStatusCode());
        assertEquals(404, service.cancelEvent(99L, 1L, "x").getStatusCode());

        assertEquals(200, service.cancelEvent(7L, 1L, "Artist ill").getStatusCode());
        assertEquals(EventStatus.CANCELLED, event.getStatus());
        assertEquals(1L, event.getStatusChangedBy());
        assertEquals("Artist ill", event.getStatusReason());
        verify(publisher).publishEvent(new EventCancelledEvent(7L));

        assertEquals(409, service.cancelEvent(7L, 1L, "again").getStatusCode(), "already cancelled");
        assertEquals(409, service.setStatus(7L, "APPROVED").getStatusCode(), "approve cannot undo a cancel");
    }

    @Test
    void rescheduleMovesTheDatesKeepsTheOriginalOnesAndPassesThePreviousDates() {
        assertEquals(400, service.rescheduleEvent(7L, 1L, TODAY.plusDays(20), TODAY.plusDays(20), null).getStatusCode(), "reason");
        assertEquals(400, service.rescheduleEvent(7L, 1L, null, null, "x").getStatusCode());
        assertEquals(400, service.rescheduleEvent(7L, 1L, TODAY.plusDays(20), TODAY.plusDays(19), "x").getStatusCode());
        assertEquals(400, service.rescheduleEvent(7L, 1L, TODAY.minusDays(1), TODAY, "x").getStatusCode(), "past");
        assertEquals(400, service.rescheduleEvent(7L, 1L, TODAY.plusDays(10), TODAY.plusDays(11), "x").getStatusCode(), "same dates");

        assertEquals(200, service.rescheduleEvent(7L, 1L, TODAY.plusDays(20), TODAY.plusDays(21), "Weather").getStatusCode());
        assertEquals(EventStatus.RESCHEDULED, event.getStatus());
        assertEquals(TODAY.plusDays(20), event.getStartsOn());
        assertEquals(TODAY.plusDays(10), event.getOriginalStartsOn());
        verify(publisher).publishEvent(new EventRescheduledEvent(7L, TODAY.plusDays(10), TODAY.plusDays(11)));

        assertEquals(200, service.rescheduleEvent(7L, 1L, TODAY.plusDays(30), null, "Again").getStatusCode(), "a moved event can move again");
        assertEquals(TODAY.plusDays(10), event.getOriginalStartsOn(), "the very first dates are kept");
        assertEquals(TODAY.plusDays(30), event.getEndsOn(), "one-day event when no end date is given");
        verify(publisher).publishEvent(new EventRescheduledEvent(7L, TODAY.plusDays(20), TODAY.plusDays(21)));
    }

    @Test
    void pendingOrRejectedEventsCannotBeCancelledOrMovedAndTitleClashesAreRefused() {
        event.setStatus(EventStatus.PENDING_REVIEW);
        assertEquals(409, service.cancelEvent(7L, 1L, "x").getStatusCode());
        assertEquals(409, service.rescheduleEvent(7L, 1L, TODAY.plusDays(20), null, "x").getStatusCode());
        verify(publisher, never()).publishEvent(any());

        event.setStatus(EventStatus.APPROVED);
        Event clash = new Event();
        clash.setId(8L);
        when(repository.findByTitleNormalizedAndStartsOnAndCity("rock night", TODAY.plusDays(20), "Yerevan")).thenReturn(Optional.of(clash));
        assertEquals(409, service.rescheduleEvent(7L, 1L, TODAY.plusDays(20), null, "x").getStatusCode());
    }

    @Test
    void collectorHintsNeverChangeTheStatus() {
        Event gone = new Event();
        gone.setId(9L);
        gone.setStatus(EventStatus.APPROVED);
        event.setMissingFromSourceSince(TODAY.minusDays(3));
        when(repository.findBySourceNameAndStatusInAndEndsOnGreaterThanEqual(eq("tkt.am"), anyCollection(), eq(TODAY)))
                .thenReturn(List.of(event, gone));

        assertEquals(1, service.flagMissingFromSource("tkt.am", Set.of(7L)));
        assertNull(event.getMissingFromSourceSince(), "seen again");
        assertEquals(TODAY, gone.getMissingFromSourceSince());
        assertEquals(EventStatus.APPROVED, gone.getStatus());
        assertEquals(0, service.flagMissingFromSource(" ", Set.of()));
    }
}
