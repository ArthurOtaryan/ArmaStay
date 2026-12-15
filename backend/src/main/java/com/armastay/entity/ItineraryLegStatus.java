package com.armastay.entity;

/** One leg of a route: planned, held (unpaid booking), confirmed, released by compensation, or cancelled later. */
public enum ItineraryLegStatus {
    PLANNED, HELD, CONFIRMED, RELEASED, CANCELLED
}
