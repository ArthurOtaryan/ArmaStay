package com.armastay.repository;

import com.armastay.entity.Booking;
import com.armastay.entity.BookingStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface BookingRepository extends JpaRepository<Booking, Long>, BookingRowLock {

    Optional<Booking> findByBookingConfirmationCode(String confirmationCode);

    @EntityGraph(attributePaths = {"room", "user"})
    @Query("SELECT b FROM Booking b")
    Page<Booking> findAllDetailed(Pageable pageable);

    @EntityGraph(attributePaths = {"room", "user"})
    @Query("SELECT b FROM Booking b WHERE b.bookingConfirmationCode = :code")
    Optional<Booking> findDetailedByConfirmationCode(@Param("code") String code);

    @EntityGraph(attributePaths = {"room", "room.owner", "user"})
    @Query("SELECT b FROM Booking b WHERE b.id = :id")
    Optional<Booking> findByIdWithDetails(@Param("id") Long id);

    @EntityGraph(attributePaths = {"room", "room.owner", "user"})
    @Query("SELECT b FROM Booking b WHERE b.paymentIntentId = :paymentIntentId")
    Optional<Booking> findDetailedByPaymentIntentId(@Param("paymentIntentId") String paymentIntentId);

    Optional<Booking> findByPaymentIntentId(String paymentIntentId);

    List<Booking> findByRoomId(Long roomId);

    List<Booking> findByItineraryIdAndStatus(Long itineraryId, BookingStatus status);

    /** Bookings linked to one event (event protection, EVP-4/5). */
    List<Booking> findByLinkedEventIdAndStatus(Long linkedEventId, BookingStatus status);

    List<Booking> findByUser_IdAndLinkedEventIdIsNotNull(Long userId);

    List<Booking> findByUser_IdInAndStatus(Collection<Long> userIds, BookingStatus status);

    List<Booking> findByUser_IdInAndRoom_IdIn(Collection<Long> userIds, Collection<Long> roomIds);

    @EntityGraph(attributePaths = "user")
    @Query("""
            SELECT b FROM Booking b
            WHERE b.room.id = :roomId
              AND b.checkInDate < :checkOut
              AND b.checkOutDate > :checkIn
              AND b.status <> com.armastay.entity.BookingStatus.CANCELLED
            """)
    List<Booking> findDateOverlaps(
            @Param("roomId") Long roomId,
            @Param("checkIn") LocalDate checkIn,
            @Param("checkOut") LocalDate checkOut
    );

    @Query("""
            SELECT b FROM Booking b
            WHERE b.room.id = :roomId
              AND b.user.id = :userId
              AND b.status = com.armastay.entity.BookingStatus.PENDING_PAYMENT
              AND b.checkInDate < :checkOut
              AND b.checkOutDate > :checkIn
            """)
    List<Booking> findPendingOverlapsForUser(
            @Param("roomId") Long roomId,
            @Param("userId") Long userId,
            @Param("checkIn") LocalDate checkIn,
            @Param("checkOut") LocalDate checkOut
    );

    @EntityGraph(attributePaths = {"room", "user"})
    @Query("SELECT b FROM Booking b WHERE b.room.owner.id = :ownerId ORDER BY b.checkInDate DESC, b.id DESC")
    List<Booking> findIncomingByOwnerId(@Param("ownerId") Long ownerId);

    @Query("""
            SELECT b.room.id, MIN(b.checkInDate)
            FROM Booking b
            WHERE b.room.owner.id = :ownerId
              AND b.status = com.armastay.entity.BookingStatus.CONFIRMED
              AND b.checkInDate >= :today
            GROUP BY b.room.id
            """)
    List<Object[]> findNextCheckInByOwner(@Param("ownerId") Long ownerId, @Param("today") LocalDate today);

    /** Room id, check-in, check-out of stays that hold a room in [from, to), for one city and kind (price suggestions). */
    @Query("""
            SELECT b.room.id, b.checkInDate, b.checkOutDate FROM Booking b
            WHERE b.room.city = :city AND b.room.propertyKind = :kind
              AND b.status IN (com.armastay.entity.BookingStatus.CONFIRMED,
                               com.armastay.entity.BookingStatus.PENDING_PAYMENT)
              AND b.checkInDate < :to AND b.checkOutDate > :from
            """)
    List<Object[]> findStaysInCity(@Param("city") String city,
                                   @Param("kind") com.armastay.entity.PropertyKind kind,
                                   @Param("from") LocalDate from,
                                   @Param("to") LocalDate to);

    List<Booking> findByStatusAndCreatedAtBefore(BookingStatus status, Instant createdAt);

    long countByStatusAndCreatedAtAfter(BookingStatus status, Instant createdAt);

    boolean existsByBookingConfirmationCode(String bookingConfirmationCode);

    boolean existsByRoomIdAndUserId(Long roomId, Long userId);

    boolean existsByRoomIdAndUserIdAndStatusAndCheckOutDateLessThanEqual(
            Long roomId,
            Long userId,
            BookingStatus status,
            LocalDate checkOutDate
    );

    boolean existsByRoomId(Long roomId);

    boolean existsByRoomIdAndStatusNot(Long roomId, BookingStatus status);

    boolean existsByUserIdAndCheckOutDateAfter(Long userId, LocalDate date);

    boolean existsByUserIdAndStatusNotAndCheckOutDateAfter(Long userId, BookingStatus status, LocalDate date);
}
