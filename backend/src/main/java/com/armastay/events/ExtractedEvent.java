package com.armastay.events;

import java.time.LocalDate;

/**
 * One event as the LLM read it from a page, before validation.
 * popularity (1–5), audienceScope and popularityReason are the model's judgement; the rest are facts
 * that {@link EventValidator} checks against the source text.
 */
public record ExtractedEvent(
        String title,
        String category,
        LocalDate startsOn,
        LocalDate endsOn,
        String city,
        String venueName,
        Integer expectedAttendance,
        String audienceScope,
        Integer popularity,
        String popularityReason,
        Double confidence
) {
}
