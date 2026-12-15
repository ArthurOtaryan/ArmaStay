package com.armastay.repository;

import com.armastay.entity.Event;
import com.armastay.entity.EventStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface EventRepository extends JpaRepository<Event, Long> {

    Optional<Event> findByTitleNormalizedAndStartsOnAndCity(String titleNormalized, LocalDate startsOn, String city);

    List<Event> findByStatusOrderByStartsOnAsc(EventStatus status);

    List<Event> findAllByOrderByStartsOnAsc();

    /** Approved events that have not ended by {@code from}. */
    List<Event> findByStatusAndEndsOnGreaterThanEqualOrderByStartsOnAsc(EventStatus status, LocalDate from);

    List<Event> findByStatusInAndEndsOnGreaterThanEqualOrderByStartsOnAsc(java.util.Collection<EventStatus> statuses, LocalDate from);

    /** Events guests see that have not ended: approved or rescheduled (cancelled ones are left out). */
    default List<Event> findActiveFrom(LocalDate from) {
        return findByStatusInAndEndsOnGreaterThanEqualOrderByStartsOnAsc(List.of(EventStatus.APPROVED, EventStatus.RESCHEDULED), from);
    }

    /** Upcoming active events of one source, for the collector's "disappeared from the source" hint. */
    List<Event> findBySourceNameAndStatusInAndEndsOnGreaterThanEqual(String sourceName, java.util.Collection<EventStatus> statuses, LocalDate from);

    List<Event> findByMissingFromSourceSinceIsNotNullOrderByStartsOnAsc();

    boolean existsByDemoTrue();
}
