package com.armastay.repository;

import com.armastay.entity.Itinerary;
import com.armastay.entity.ItineraryStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ItineraryRepository extends JpaRepository<Itinerary, Long> {

    @Query("SELECT DISTINCT i FROM Itinerary i LEFT JOIN FETCH i.legs WHERE i.id = :id")
    Optional<Itinerary> findWithLegs(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM Itinerary i WHERE i.id = :id")
    Optional<Itinerary> findByIdForUpdate(@Param("id") Long id);

    Optional<Itinerary> findByPaymentIntentId(String paymentIntentId);

    List<Itinerary> findByGuestIdOrderByCreatedAtDesc(Long guestId);

    List<Itinerary> findByStatusInAndHoldExpiresAtBefore(Collection<ItineraryStatus> statuses, LocalDateTime time);

    List<Itinerary> findByStatusIn(Collection<ItineraryStatus> statuses);
}
