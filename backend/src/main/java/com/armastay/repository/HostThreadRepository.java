package com.armastay.repository;

import com.armastay.entity.HostThread;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface HostThreadRepository extends JpaRepository<HostThread, Long> {

    @EntityGraph(attributePaths = {"guest", "host", "room"})
    Optional<HostThread> findByGuestIdAndRoomId(Long guestId, Long roomId);

    @EntityGraph(attributePaths = {"guest", "host", "room"})
    List<HostThread> findByGuestIdOrderByLastMessageAtDesc(Long guestId);

    @EntityGraph(attributePaths = {"guest", "host", "room"})
    List<HostThread> findByHostIdOrderByLastMessageAtDesc(Long hostId);

    @EntityGraph(attributePaths = {"guest", "host", "room"})
    @Query("SELECT t FROM HostThread t WHERE t.id = :id")
    Optional<HostThread> findWithPartiesById(@Param("id") Long id);
}
