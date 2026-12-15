package com.armastay.repository;

import com.armastay.entity.EventProtectionCase;
import com.armastay.entity.ProtectionCaseStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface EventProtectionCaseRepository extends JpaRepository<EventProtectionCase, Long> {

    Optional<EventProtectionCase> findByBookingId(Long bookingId);

    /** The row lock every money step takes first: two workers never refund the same case. */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("SELECT c FROM EventProtectionCase c WHERE c.id = :id")
    Optional<EventProtectionCase> findByIdForUpdate(@org.springframework.data.repository.query.Param("id") Long id);

    List<EventProtectionCase> findByStatusAndAttemptsLessThan(ProtectionCaseStatus status, int attempts);

    List<EventProtectionCase> findByBookingIdIn(java.util.Collection<Long> bookingIds);

    List<EventProtectionCase> findByEventIdOrderByIdAsc(Long eventId);

    List<EventProtectionCase> findByStatusAndDecideByBefore(ProtectionCaseStatus status, LocalDate date);
}
