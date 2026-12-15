package com.armastay.honesty;

/** Published when an admin approves a listing (new or with an edited description); honesty is recomputed after the commit. */
public record ListingApprovedEvent(Long roomId) {
}
