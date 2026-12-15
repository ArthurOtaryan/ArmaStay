package com.armastay.reviews;

/** Published after a review is added, edited or deleted; the summary is rebuilt after the commit. */
public record ReviewsChangedEvent(Long roomId) {
}
