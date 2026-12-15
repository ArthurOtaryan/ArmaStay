package com.armastay.events;

/** An admin cancelled an approved event (published after the change; protected bookings react to it, EVP-4). */
public record EventCancelledEvent(Long eventId) {
}
