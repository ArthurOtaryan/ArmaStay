package com.armastay.repository;

import com.armastay.entity.Booking;

/**
 * Locks for changing a booking that was already loaded. Every change of a booking's status, dates or payment must take
 * one of them and check the status after it: saving writes all columns, so a stale copy would undo someone else's
 * cancellation or payment. Callers run in a READ COMMITTED transaction.
 */
public interface BookingRowLock {

    /** Locks the listing, then the booking (always in this order), and reads the booking again. */
    void lockWithRoom(Booking booking);

    /**
     * Locks only the booking and reads it again: when the caller already holds the listing's lock, or releases route
     * legs (which never wait for a listing, so they cannot deadlock with confirmations).
     */
    void lockOnly(Booking booking);
}
