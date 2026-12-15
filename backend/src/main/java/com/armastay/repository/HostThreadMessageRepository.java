package com.armastay.repository;

import com.armastay.entity.HostThreadMessage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface HostThreadMessageRepository extends JpaRepository<HostThreadMessage, Long> {

    @EntityGraph(attributePaths = "sender")
    Page<HostThreadMessage> findByThreadIdOrderByIdDesc(Long threadId, Pageable pageable);

    Optional<HostThreadMessage> findFirstByThreadIdOrderByIdDesc(Long threadId);

    Optional<HostThreadMessage> findFirstByThreadIdAndSystemNoteFalseOrderByIdDesc(Long threadId);

    long countByThreadIdAndSenderIdNotAndReadAtIsNull(Long threadId, Long senderId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE HostThreadMessage m
            SET m.readAt = :readAt
            WHERE m.thread.id = :threadId
              AND m.sender.id <> :readerId
              AND m.readAt IS NULL
            """)
    int markIncomingRead(
            @Param("threadId") Long threadId,
            @Param("readerId") Long readerId,
            @Param("readAt") LocalDateTime readAt
    );

    @Query("""
            SELECT t.room.id, COUNT(m)
            FROM HostThreadMessage m
            JOIN m.thread t
            WHERE t.host.id = :hostId
              AND m.systemNote = false
              AND m.readAt IS NULL
              AND m.sender IS NOT NULL
              AND m.sender.id <> :hostId
            GROUP BY t.room.id
            """)
    List<Object[]> countUnreadForHostByRoom(@Param("hostId") Long hostId);
}
