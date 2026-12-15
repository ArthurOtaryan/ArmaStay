package com.armastay.service.implementations;

import com.armastay.ai.client.LlmException;
import com.armastay.dto.EventDTO;
import com.armastay.dto.Response;
import com.armastay.entity.AudienceScope;
import com.armastay.entity.Event;
import com.armastay.entity.EventCategory;
import com.armastay.entity.EventStatus;
import com.armastay.events.EventExtractor;
import com.armastay.events.EventValidator;
import com.armastay.events.PageFetcher;
import com.armastay.events.VenueCatalog;
import com.armastay.exception.OurException;
import com.armastay.repository.EventRepository;
import com.armastay.service.interfaces.IEventService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class EventService implements IEventService {

    private static final int MAX_PASTED_TEXT = 20_000;

    private final EventRepository eventRepository;
    private final EventExtractor eventExtractor;
    private final EventValidator eventValidator;
    private final VenueCatalog venueCatalog;
    private final PageFetcher pageFetcher;
    private final java.time.Clock clock;
    private final org.springframework.context.ApplicationEventPublisher publisher;

    public EventService(
            EventRepository eventRepository,
            EventExtractor eventExtractor,
            EventValidator eventValidator,
            VenueCatalog venueCatalog,
            PageFetcher pageFetcher,
            java.time.Clock clock,
            org.springframework.context.ApplicationEventPublisher publisher
    ) {
        this.eventRepository = eventRepository;
        this.eventExtractor = eventExtractor;
        this.eventValidator = eventValidator;
        this.venueCatalog = venueCatalog;
        this.pageFetcher = pageFetcher;
        this.clock = clock;
        this.publisher = publisher;
    }

    @Override
    @Transactional(readOnly = true)
    public Response listEvents(String status) {
        List<Event> events;
        try {
            events = status == null || status.isBlank()
                    ? eventRepository.findAllByOrderByStartsOnAsc()
                    : eventRepository.findByStatusOrderByStartsOnAsc(parse(EventStatus.class, status, "status"));
        } catch (OurException exception) {
            return error(400, exception.getMessage());
        }
        Response response = ok();
        response.setEventList(events.stream().map(EventService::toDto).toList());
        return response;
    }

    @Override
    @Transactional
    public Response createEvent(EventDTO request) {
        try {
            Event event = apply(new Event(), request);
            if (eventRepository.findByTitleNormalizedAndStartsOnAndCity(
                    event.getTitleNormalized(), event.getStartsOn(), event.getCity()).isPresent()) {
                return error(409, "This event already exists");
            }
            Response response = ok();
            response.setEvent(toDto(eventRepository.save(event)));
            return response;
        } catch (OurException exception) {
            return error(400, exception.getMessage());
        }
    }

    @Override
    @Transactional
    public Response updateEvent(Long id, EventDTO request) {
        try {
            Event event = eventRepository.findById(id).orElseThrow(() -> new OurException("Event not found"));
            Response response = ok();
            response.setEvent(toDto(eventRepository.save(apply(event, request))));
            return response;
        } catch (OurException exception) {
            return error("Event not found".equals(exception.getMessage()) ? 404 : 400, exception.getMessage());
        }
    }

    @Override
    @Transactional
    public Response setStatus(Long id, String status) {
        try {
            Event event = eventRepository.findById(id).orElseThrow(() -> new OurException("Event not found"));
            if (event.getStatus() == EventStatus.CANCELLED || event.getStatus() == EventStatus.RESCHEDULED) {
                // Approve/reject must not silently undo an admin's cancel or reschedule (bookings already reacted to it).
                return error(409, "This event was " + event.getStatus().name().toLowerCase(Locale.ROOT)
                        + "; approve/reject does not apply to it");
            }
            event.setStatus(parse(EventStatus.class, status, "status"));
            Response response = ok();
            response.setEvent(toDto(eventRepository.save(event)));
            return response;
        } catch (OurException exception) {
            return error("Event not found".equals(exception.getMessage()) ? 404 : 400, exception.getMessage());
        }
    }

    @Override
    public Response extractPreview(String text, String url) {
        String sourceText = text;
        String sourceName = "admin paste";
        try {
            if ((sourceText == null || sourceText.isBlank()) && url != null && !url.isBlank()) {
                sourceText = PageFetcher.text(pageFetcher.document(url.trim()));
                sourceName = java.net.URI.create(url.trim()).getHost();
            }
        } catch (Exception exception) {
            return error(400, "Could not read that page: " + exception.getMessage());
        }
        if (sourceText == null || sourceText.isBlank()) {
            return error(400, "Paste the announcement text or a URL");
        }
        if (sourceText.length() > MAX_PASTED_TEXT) {
            sourceText = sourceText.substring(0, MAX_PASTED_TEXT);
        }
        try {
            EventExtractor.Report report = eventExtractor.extract(sourceText, blankToNull(url), sourceName);
            Response response = ok();
            response.setMessage("Extracted " + report.extracted() + ", accepted " + report.events().size()
                    + (report.rejected().isEmpty() ? "" : ", dropped " + report.rejected()));
            response.setData(report.rejected());
            response.setEventList(report.events().stream().map(EventService::toDto).toList());
            return response;
        } catch (LlmException exception) {
            return error(503, "The AI provider is not available, so the text could not be read. Enter the event by hand.");
        }
    }

    @Override
    @Transactional
    public Response saveExtracted(List<EventDTO> events) {
        try {
            List<EventDTO> saved = new ArrayList<>();
            for (EventDTO dto : events == null ? List.<EventDTO>of() : events) {
                Event event = apply(new Event(), dto);
                event.setStatus(EventStatus.PENDING_REVIEW);
                saved.add(toDto(upsert(event)));
            }
            Response response = ok();
            response.setEventList(saved);
            return response;
        } catch (OurException exception) {
            return error(400, exception.getMessage());
        }
    }

    @Override
    @Transactional
    public Event upsert(Event incoming) {
        return eventRepository.findByTitleNormalizedAndStartsOnAndCity(
                        incoming.getTitleNormalized(), incoming.getStartsOn(), incoming.getCity())
                .map(existing -> {
                    EventStatus keep = existing.getStatus();
                    copyFacts(incoming, existing);
                    existing.setStatus(keep);
                    return eventRepository.save(existing);
                })
                .orElseGet(() -> eventRepository.save(incoming));
    }

    @Override
    @Transactional
    public Response cancelEvent(Long id, Long adminUserId, String reason) {
        String why = cleanReason(reason);
        if (why == null) {
            return error(400, "A reason is required");
        }
        Event event = eventRepository.findById(id).orElse(null);
        if (event == null) {
            return error(404, "Event not found");
        }
        if (event.getStatus() == null || !event.getStatus().isActive()) {
            return error(409, "Only an approved or rescheduled event can be cancelled");
        }
        event.setStatus(EventStatus.CANCELLED);
        audit(event, adminUserId, why);
        Event saved = eventRepository.save(event);
        publisher.publishEvent(new com.armastay.events.EventCancelledEvent(saved.getId()));
        Response response = ok();
        response.setEvent(toDto(saved));
        return response;
    }

    @Override
    @Transactional
    public Response rescheduleEvent(Long id, Long adminUserId, java.time.LocalDate startsOn, java.time.LocalDate endsOn, String reason) {
        String why = cleanReason(reason);
        if (why == null) {
            return error(400, "A reason is required");
        }
        if (startsOn == null) {
            return error(400, "The new start date is required");
        }
        java.time.LocalDate newEnd = endsOn == null ? startsOn : endsOn;
        if (newEnd.isBefore(startsOn)) {
            return error(400, "The new end date is before the new start date");
        }
        if (startsOn.isBefore(java.time.LocalDate.now(clock))) {
            return error(400, "The new dates are in the past");
        }
        Event event = eventRepository.findById(id).orElse(null);
        if (event == null) {
            return error(404, "Event not found");
        }
        if (event.getStatus() == null || !event.getStatus().isActive()) {
            return error(409, "Only an approved or rescheduled event can be rescheduled");
        }
        if (startsOn.equals(event.getStartsOn()) && newEnd.equals(event.getEndsOn())) {
            return error(400, "The event already has these dates");
        }
        if (eventRepository.findByTitleNormalizedAndStartsOnAndCity(event.getTitleNormalized(), startsOn, event.getCity())
                .filter(other -> !other.getId().equals(event.getId())).isPresent()) {
            return error(409, "Another event with this title already starts on that date in this city");
        }
        java.time.LocalDate previousStart = event.getStartsOn();
        java.time.LocalDate previousEnd = event.getEndsOn();
        if (event.getOriginalStartsOn() == null) {
            event.setOriginalStartsOn(previousStart);
            event.setOriginalEndsOn(previousEnd);
        }
        event.setStartsOn(startsOn);
        event.setEndsOn(newEnd);
        event.setStatus(EventStatus.RESCHEDULED);
        audit(event, adminUserId, why);
        Event saved = eventRepository.save(event);
        publisher.publishEvent(new com.armastay.events.EventRescheduledEvent(saved.getId(), previousStart, previousEnd));
        Response response = ok();
        response.setEvent(toDto(saved));
        return response;
    }

    @Override
    @Transactional
    public int flagMissingFromSource(String sourceName, java.util.Set<Long> seenEventIds) {
        if (sourceName == null || sourceName.isBlank()) {
            return 0;
        }
        java.time.LocalDate today = java.time.LocalDate.now(clock);
        int flagged = 0;
        for (Event event : eventRepository.findBySourceNameAndStatusInAndEndsOnGreaterThanEqual(
                sourceName, List.of(EventStatus.APPROVED, EventStatus.RESCHEDULED), today)) {
            boolean seen = seenEventIds != null && seenEventIds.contains(event.getId());
            if (seen && event.getMissingFromSourceSince() != null) {
                event.setMissingFromSourceSince(null);
                eventRepository.save(event);
            } else if (!seen && event.getMissingFromSourceSince() == null) {
                event.setMissingFromSourceSince(today);
                eventRepository.save(event);
                flagged++;
            }
        }
        return flagged;
    }

    @Override
    @Transactional(readOnly = true)
    public Response sourceHints() {
        Response response = ok();
        response.setEventList(eventRepository.findByMissingFromSourceSinceIsNotNullOrderByStartsOnAsc().stream()
                .filter(event -> event.getStatus() != null && event.getStatus().isActive())
                .map(EventService::toDto).toList());
        return response;
    }

    private void audit(Event event, Long adminUserId, String reason) {
        event.setStatusChangedAt(java.time.LocalDateTime.now(clock));
        event.setStatusChangedBy(adminUserId);
        event.setStatusReason(reason);
    }

    private static String cleanReason(String reason) {
        if (reason == null || reason.isBlank()) {
            return null;
        }
        String trimmed = reason.trim();
        return trimmed.length() > 500 ? trimmed.substring(0, 500) : trimmed;
    }

    /** Admin form or reviewed preview → entity, with the same city and venue rules as extraction. */
    private Event apply(Event event, EventDTO request) {
        if (request == null || request.getTitle() == null || request.getTitle().isBlank()) {
            throw new OurException("Title is required");
        }
        if (request.getStartsOn() == null) {
            throw new OurException("Start date is required");
        }
        if (request.getEndsOn() != null && request.getEndsOn().isBefore(request.getStartsOn())) {
            throw new OurException("End date is before the start date");
        }
        String city = eventValidator.canonicalCity(request.getCity())
                .orElseThrow(() -> new OurException("Unknown city: " + request.getCity()));
        event.setTitle(request.getTitle().trim());
        event.setTitleNormalized(EventExtractor.normalizeTitle(request.getTitle()));
        event.setCategory(request.getCategory() == null ? EventCategory.OTHER
                : parse(EventCategory.class, request.getCategory(), "category"));
        event.setStartsOn(request.getStartsOn());
        event.setEndsOn(request.getEndsOn() == null ? request.getStartsOn() : request.getEndsOn());
        event.setCity(city);
        if (request.getLatitude() != null && request.getLongitude() != null) {
            event.setVenueName(blankToNull(request.getVenueName()));
            event.setLatitude(request.getLatitude());
            event.setLongitude(request.getLongitude());
            event.setVenueApproximate(Boolean.TRUE.equals(request.getVenueApproximate()));
        } else {
            venueCatalog.locate(request.getVenueName(), city).ifPresent(location -> {
                event.setVenueName(location.venueName());
                event.setLatitude(location.latitude());
                event.setLongitude(location.longitude());
                event.setVenueApproximate(location.approximate());
            });
        }
        if (request.getExpectedAttendance() != null && request.getExpectedAttendance() <= 0) {
            throw new OurException("Expected attendance must be positive");
        }
        event.setExpectedAttendance(request.getExpectedAttendance());
        event.setAudienceScope(request.getAudienceScope() == null ? AudienceScope.LOCAL
                : parse(AudienceScope.class, request.getAudienceScope(), "audienceScope"));
        int popularity = request.getPopularity() == null ? 1 : request.getPopularity();
        if (popularity < 1 || popularity > 5) {
            throw new OurException("Popularity must be 1 to 5");
        }
        event.setPopularity(popularity);
        BigDecimal confidence = request.getExtractionConfidence();
        if (confidence != null && (confidence.signum() < 0 || confidence.compareTo(BigDecimal.ONE) > 0)) {
            throw new OurException("Confidence must be between 0 and 1");
        }
        event.setExtractionConfidence(confidence);
        event.setPopularityReason(truncate(request.getPopularityReason(), 500));
        event.setSourceName(truncate(blankToNull(request.getSourceName()), 100));
        event.setSourceUrl(truncate(webUrlOrThrow(request.getSourceUrl()), 1000));
        event.setSourceExcerpt(request.getSourceExcerpt());
        if (request.getStatus() != null) {
            event.setStatus(parse(EventStatus.class, request.getStatus(), "status"));
        }
        if (request.getDemo() != null) {
            event.setDemo(request.getDemo());
        }
        return event;
    }

    private static void copyFacts(Event from, Event to) {
        to.setTitle(from.getTitle());
        to.setCategory(from.getCategory());
        to.setEndsOn(from.getEndsOn());
        to.setVenueName(from.getVenueName());
        to.setLatitude(from.getLatitude());
        to.setLongitude(from.getLongitude());
        to.setVenueApproximate(from.isVenueApproximate());
        to.setExpectedAttendance(from.getExpectedAttendance());
        to.setAudienceScope(from.getAudienceScope());
        to.setPopularity(from.getPopularity());
        to.setExtractionConfidence(from.getExtractionConfidence());
        to.setPopularityReason(from.getPopularityReason());
        to.setSourceName(from.getSourceName());
        to.setSourceUrl(from.getSourceUrl());
        to.setSourceExcerpt(from.getSourceExcerpt());
    }

    public static EventDTO toDto(Event event) {
        EventDTO dto = new EventDTO();
        dto.setId(event.getId());
        dto.setTitle(event.getTitle());
        dto.setCategory(event.getCategory() == null ? null : event.getCategory().name());
        dto.setStartsOn(event.getStartsOn());
        dto.setEndsOn(event.getEndsOn());
        dto.setCity(event.getCity());
        dto.setVenueName(event.getVenueName());
        dto.setLatitude(event.getLatitude());
        dto.setLongitude(event.getLongitude());
        dto.setVenueApproximate(event.isVenueApproximate());
        dto.setExpectedAttendance(event.getExpectedAttendance());
        dto.setAudienceScope(event.getAudienceScope() == null ? null : event.getAudienceScope().name());
        dto.setPopularity(event.getPopularity());
        dto.setExtractionConfidence(event.getExtractionConfidence());
        dto.setPopularityReason(event.getPopularityReason());
        dto.setSourceName(event.getSourceName());
        dto.setSourceUrl(event.getSourceUrl());
        dto.setSourceExcerpt(event.getSourceExcerpt());
        dto.setStatus(event.getStatus() == null ? null : event.getStatus().name());
        dto.setDemo(event.isDemo());
        dto.setOriginalStartsOn(event.getOriginalStartsOn());
        dto.setOriginalEndsOn(event.getOriginalEndsOn());
        dto.setStatusChangedAt(event.getStatusChangedAt());
        dto.setStatusReason(event.getStatusReason());
        dto.setMissingFromSourceSince(event.getMissingFromSourceSince());
        return dto;
    }

    private static <E extends Enum<E>> E parse(Class<E> type, String value, String field) {
        try {
            return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
        } catch (Exception exception) {
            throw new OurException("Invalid " + field + ": " + value);
        }
    }

    /** Shown as a public link on room pages: only http(s), so a "javascript:" URL can never be stored. */
    static String webUrlOrThrow(String value) {
        String url = blankToNull(value);
        if (url == null) {
            return null;
        }
        url = url.trim();
        String lower = url.toLowerCase(java.util.Locale.ROOT);
        if (!(lower.startsWith("https://") || lower.startsWith("http://")) || url.chars().anyMatch(Character::isWhitespace)) {
            throw new OurException("Source URL must start with http:// or https://");
        }
        return url;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }

    private static Response ok() {
        Response response = new Response();
        response.setStatusCode(200);
        response.setMessage("successful");
        return response;
    }

    private static Response error(int status, String message) {
        Response response = new Response();
        response.setStatusCode(status);
        response.setMessage(message);
        return response;
    }
}
