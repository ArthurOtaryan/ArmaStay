package com.armastay.events;

import java.time.LocalDate;

/** An admin moved an event; previous dates are the ones bookings were made for (EVP-5 shifts stays by the same days). */
public record EventRescheduledEvent(Long eventId, LocalDate previousStartsOn, LocalDate previousEndsOn) {
}
