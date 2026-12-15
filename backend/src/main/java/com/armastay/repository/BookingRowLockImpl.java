package com.armastay.repository;

import com.armastay.entity.Booking;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

public class BookingRowLockImpl implements BookingRowLock {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public void lockWithRoom(Booking booking) {
        if (booking.getRoom() != null && booking.getRoom().getId() != null) {
            entityManager.createNativeQuery("SELECT id FROM rooms WHERE id = :id FOR UPDATE")
                    .setParameter("id", booking.getRoom().getId()).getResultList();
        }
        lockOnly(booking);
    }

    @Override
    public void lockOnly(Booking booking) {
        // Native, so only the booking row is locked: a lock through the entity could also take its joined guest row.
        entityManager.createNativeQuery("SELECT id FROM bookings WHERE id = :id FOR UPDATE")
                .setParameter("id", booking.getId()).getResultList();
        entityManager.refresh(booking);
    }
}
