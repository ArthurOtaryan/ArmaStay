package com.armastay.repository;

import com.armastay.entity.PriceAdjustment;
import com.armastay.entity.PriceAdjustmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface PriceAdjustmentRepository extends JpaRepository<PriceAdjustment, Long> {

    List<PriceAdjustment> findByRoomIdOrderByStayDateAsc(Long roomId);

    List<PriceAdjustment> findByRoomIdAndStayDateGreaterThanEqualOrderByStayDateAsc(Long roomId, LocalDate from);

    /** Accepted nights of one stay [checkIn, checkOut). */
    @Query("""
            SELECT p FROM PriceAdjustment p
            WHERE p.roomId = :roomId AND p.status = com.armastay.entity.PriceAdjustmentStatus.ACCEPTED
              AND p.stayDate >= :checkIn AND p.stayDate < :checkOut
            """)
    List<PriceAdjustment> findAccepted(@Param("roomId") Long roomId,
                                       @Param("checkIn") LocalDate checkIn,
                                       @Param("checkOut") LocalDate checkOut);

    /** Accepted nights of many listings for one stay, in one query (price traffic light on search cards). */
    @Query("""
            SELECT p FROM PriceAdjustment p
            WHERE p.roomId IN :roomIds AND p.status = com.armastay.entity.PriceAdjustmentStatus.ACCEPTED
              AND p.stayDate >= :checkIn AND p.stayDate < :checkOut
            """)
    List<PriceAdjustment> findAcceptedForRooms(@Param("roomIds") java.util.Collection<Long> roomIds,
                                               @Param("checkIn") LocalDate checkIn,
                                               @Param("checkOut") LocalDate checkOut);

    @Modifying
    @Query("""
            UPDATE PriceAdjustment p SET p.status = com.armastay.entity.PriceAdjustmentStatus.EXPIRED
            WHERE p.status = com.armastay.entity.PriceAdjustmentStatus.SUGGESTED AND p.stayDate < :today
            """)
    int expireBefore(@Param("today") LocalDate today);

    long countByRoomIdAndStatus(Long roomId, PriceAdjustmentStatus status);
}
