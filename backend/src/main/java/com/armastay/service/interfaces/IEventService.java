package com.armastay.service.interfaces;

import com.armastay.dto.EventDTO;
import com.armastay.dto.Response;
import com.armastay.entity.Event;

import java.util.List;

public interface IEventService {

    Response listEvents(String status);

    Response createEvent(EventDTO request);

    Response updateEvent(Long id, EventDTO request);

    Response setStatus(Long id, String status);

    /** LLM extraction from pasted text or a URL; returns unsaved previews and drop counts. */
    Response extractPreview(String text, String url);

    /** Saves reviewed previews as PENDING_REVIEW (duplicates update the existing event). */
    Response saveExtracted(List<EventDTO> events);

    /** Insert or update by (title, start date, city); an existing event keeps its review status. */
    Event upsert(Event event);

    /** Admin only: the event will not happen. A reason is required; protected bookings are handled after the commit. */
    Response cancelEvent(Long id, Long adminUserId, String reason);

    /** Admin only: the event moves to new dates (a reason is required); bookings for it can move too. */
    Response rescheduleEvent(Long id, Long adminUserId, java.time.LocalDate startsOn, java.time.LocalDate endsOn, String reason);

    /**
     * Collector hint: after reading a source, flag its upcoming active events that were not seen this time and clear the
     * flag of those seen again. Never changes a status. Returns how many events got newly flagged.
     */
    int flagMissingFromSource(String sourceName, java.util.Set<Long> seenEventIds);

    /** Active events the collector no longer finds at their source (for the admin to check). */
    Response sourceHints();
}
