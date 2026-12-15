package com.armastay.honesty;

/** An admin changed the description of an approved listing directly (hosts' edits go through moderation instead). */
public record ListingDescriptionChangedEvent(Long roomId) {
}
