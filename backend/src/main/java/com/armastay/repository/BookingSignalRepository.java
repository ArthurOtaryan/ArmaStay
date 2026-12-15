package com.armastay.repository;

import com.armastay.entity.BookingSignal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface BookingSignalRepository extends JpaRepository<BookingSignal, Long> {

    /** Which of these device hashes were used by more than {@code accounts} different guests (popular browsers). */
    @Query("SELECT s.deviceHash FROM BookingSignal s, Booking b WHERE b.id = s.bookingId AND s.deviceHash IN :devices "
            + "GROUP BY s.deviceHash HAVING COUNT(DISTINCT b.user.id) > :accounts")
    List<String> findDevicesOfMoreAccountsThan(@Param("devices") Collection<String> devices, @Param("accounts") long accounts);

    /** Retention: signals older than trust.retention-days are removed for good. */
    @Modifying
    @Query("DELETE FROM BookingSignal s WHERE s.createdAt < :before")
    int deleteOlderThan(@Param("before") LocalDateTime before);
}
