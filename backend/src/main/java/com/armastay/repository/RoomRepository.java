package com.armastay.repository;

import com.armastay.entity.Room;
import com.armastay.entity.RoomModerationStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface RoomRepository extends JpaRepository<Room, Long>, RoomRepositoryCustom {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Room r WHERE r.id = :roomId")
    Optional<Room> findByIdForUpdate(@Param("roomId") Long roomId);

    @EntityGraph(attributePaths = "bookings")
    @Query("SELECT r FROM Room r WHERE r.id = :roomId")
    Optional<Room> findByIdWithBookings(@Param("roomId") Long roomId);

    @Query("SELECT DISTINCT r.roomType FROM Room r WHERE r.moderationStatus = com.armastay.entity.RoomModerationStatus.APPROVED")
    List<String> findDistinctRoomTypes();

    @Query("SELECT DISTINCT r.city FROM Room r WHERE r.city IS NOT NULL AND r.moderationStatus = com.armastay.entity.RoomModerationStatus.APPROVED ORDER BY r.city")
    List<String> findDistinctCities();


    @EntityGraph(attributePaths = {"images", "hotel"})
    @Query("SELECT r FROM Room r WHERE r.moderationStatus = com.armastay.entity.RoomModerationStatus.APPROVED AND r.roomType LIKE %:roomType% AND r.id NOT IN (SELECT bk.room.id FROM Booking bk WHERE" +
            " (bk.status = com.armastay.entity.BookingStatus.CONFIRMED OR (bk.status = com.armastay.entity.BookingStatus.PENDING_PAYMENT AND bk.createdAt > :pendingCutoff))" +
            " AND (bk.checkInDate < :checkOutDate) AND (bk.checkOutDate > :checkInDate))" +
            " AND r.id NOT IN (SELECT sb.room.id FROM StayBlock sb WHERE sb.startDate < :checkOutDate AND sb.endDate > :checkInDate)")
    List<Room> findAvailableRoomsByDatesAndTypes(
            @Param("checkInDate") LocalDate checkInDate,
            @Param("checkOutDate") LocalDate checkOutDate,
            @Param("roomType") String roomType,
            @Param("pendingCutoff") Instant pendingCutoff);


    @EntityGraph(attributePaths = {"images", "hotel"})
    @Query("SELECT r FROM Room r WHERE r.moderationStatus = com.armastay.entity.RoomModerationStatus.APPROVED AND r.id NOT IN (SELECT bk.room.id FROM Booking bk WHERE" +
            " (bk.status = com.armastay.entity.BookingStatus.CONFIRMED OR (bk.status = com.armastay.entity.BookingStatus.PENDING_PAYMENT AND bk.createdAt > :pendingCutoff))" +
            " AND (bk.checkInDate < :checkOutDate) AND (bk.checkOutDate > :checkInDate))" +
            " AND r.id NOT IN (SELECT sb.room.id FROM StayBlock sb WHERE sb.startDate < :checkOutDate AND sb.endDate > :checkInDate)")
    List<Room> findAvailableRoomsByDates(
            @Param("checkInDate") LocalDate checkInDate,
            @Param("checkOutDate") LocalDate checkOutDate,
            @Param("pendingCutoff") Instant pendingCutoff);

    List<Room> findByModerationStatus(RoomModerationStatus status, Sort sort);

    long countByCityAndPropertyKindAndModerationStatus(String city, com.armastay.entity.PropertyKind kind, RoomModerationStatus status);

    @EntityGraph(attributePaths = {"images", "hotel"})
    @Query("SELECT r FROM Room r")
    Page<Room> findAllWithCatalog(Pageable pageable);

    @EntityGraph(attributePaths = {"images", "hotel"})
    @Query("SELECT r FROM Room r WHERE r.moderationStatus = :status")
    Page<Room> findByModerationStatusWithCatalog(@Param("status") RoomModerationStatus status, Pageable pageable);

    List<Room> findByOwnerIdOrderByIdDesc(Long ownerId);

    /** Listings guests can see now, in one query (favorites). */
    @Query("SELECT r FROM Room r WHERE r.id IN :ids AND r.moderationStatus = com.armastay.entity.RoomModerationStatus.APPROVED")
    List<Room> findApprovedByIds(@Param("ids") java.util.Collection<Long> ids);

    /** Every listing of these owners (review trust: is the author a competitor?). */
    List<Room> findByOwnerIdIn(java.util.Collection<Long> ownerIds);

    /** Invented demo listings (dev profile only). */
    List<Room> findByDemoTrueOrderByIdAsc();

    @EntityGraph(attributePaths = "images")
    @Query("SELECT r FROM Room r WHERE r.id = :id AND r.owner.id = :ownerId")
    Optional<Room> findByIdAndOwnerIdWithImages(@Param("id") Long id, @Param("ownerId") Long ownerId);

    @EntityGraph(attributePaths = {"owner", "images"})
    @Query("SELECT r FROM Room r WHERE r.moderationStatus = :status ORDER BY r.id DESC")
    List<Room> findForModerationByStatus(@Param("status") RoomModerationStatus status);

    @EntityGraph(attributePaths = {"owner", "images"})
    @Query("SELECT r FROM Room r ORDER BY r.id DESC")
    List<Room> findAllForModeration();

    @EntityGraph(attributePaths = {"owner", "images"})
    @Query("SELECT r FROM Room r WHERE r.id = :id")
    Optional<Room> findByIdWithImagesAndOwner(@Param("id") Long id);

    List<Room> findByHotelIdAndModerationStatusAndIdNot(Long hotelId, RoomModerationStatus status, Long id);

    List<Room> findByHotelIdOrderByIdAsc(Long hotelId);

    long countByHotelId(Long hotelId);

    long countByModerationStatus(RoomModerationStatus status);

    List<Room> findByHotelIsNull();

    /** Recomputes rooms.avg_rating / review_count from reviews for one listing. */
    @Modifying
    @Transactional
    @Query(value = """
            UPDATE rooms r
            SET r.avg_rating = (SELECT AVG(v.rating) FROM reviews v WHERE v.room_id = r.id),
                r.review_count = (SELECT COUNT(*) FROM reviews v WHERE v.room_id = r.id)
            WHERE r.id = :roomId
            """, nativeQuery = true)
    int refreshRatingStats(@Param("roomId") Long roomId);

    @Modifying
    @Transactional
    @Query(value = """
            UPDATE rooms r
            SET r.avg_rating = (SELECT AVG(v.rating) FROM reviews v WHERE v.room_id = r.id),
                r.review_count = (SELECT COUNT(*) FROM reviews v WHERE v.room_id = r.id)
            """, nativeQuery = true)
    int refreshAllRatingStats();
}
