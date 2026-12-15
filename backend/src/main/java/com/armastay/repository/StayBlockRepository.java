package com.armastay.repository;

import com.armastay.entity.StayBlock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface StayBlockRepository extends JpaRepository<StayBlock, Long> {

    List<StayBlock> findByRoomIdOrderByStartDateAsc(Long roomId);

    @Query("""
            SELECT COUNT(b) FROM StayBlock b
            WHERE b.room.id = :roomId
              AND b.startDate < :endDate
              AND b.endDate > :startDate
            """)
    long countOverlapping(
            @Param("roomId") Long roomId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate
    );

    default boolean existsOverlapping(Long roomId, LocalDate startDate, LocalDate endDate) {
        return countOverlapping(roomId, startDate, endDate) > 0;
    }

    @Query("""
            SELECT b FROM StayBlock b
            WHERE b.id = :blockId AND b.room.id = :roomId AND b.room.owner.id = :ownerId
            """)
    Optional<StayBlock> findByIdAndRoomIdAndOwnerId(
            @Param("blockId") Long blockId,
            @Param("roomId") Long roomId,
            @Param("ownerId") Long ownerId
    );
}
