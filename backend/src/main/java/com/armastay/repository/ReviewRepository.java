package com.armastay.repository;

import com.armastay.entity.Review;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ReviewRepository extends JpaRepository<Review, Long> {
    @EntityGraph(attributePaths = {"user", "room"})
    List<Review> findByRoomId(Long roomId);

    /** Reviews of one listing with their authors, in one query (review trust). */
    @Query("SELECT r FROM Review r LEFT JOIN FETCH r.user WHERE r.room.id = :roomId ORDER BY r.id")
    List<Review> findWithAuthorsByRoomId(@Param("roomId") Long roomId);

    @Query("SELECT r FROM Review r JOIN FETCH r.room LEFT JOIN FETCH r.user WHERE r.id IN :ids")
    List<Review> findWithAuthorsByIds(@Param("ids") java.util.Collection<Long> ids);

    /** [author id, rating] of every review these authors wrote, on any listing. */
    @Query("SELECT r.user.id, r.rating FROM Review r WHERE r.user.id IN :authorIds")
    List<Object[]> findAuthorRatings(@Param("authorIds") java.util.Collection<Long> authorIds);

    @EntityGraph(attributePaths = {"user", "room"})
    List<Review> findByUserId(Long userId);

    /** Reviews of the host's own listings, newest first, with author and listing loaded. */
    @Query("SELECT r FROM Review r JOIN FETCH r.room room LEFT JOIN FETCH r.user WHERE room.owner.id = :ownerId ORDER BY r.createdAt DESC, r.id DESC")
    List<Review> findForOwner(@Param("ownerId") Long ownerId);

    @EntityGraph(attributePaths = {"user", "room"})
    @Query("SELECT r FROM Review r WHERE r.id = :id")
    Optional<Review> findByIdWithDetails(@Param("id") Long id);

    boolean existsByUserIdAndRoomId(Long userId, Long roomId);

    @Query("SELECT r.room.id AS roomId, AVG(r.rating) AS avgRating, COUNT(r) AS reviewCount " +
            "FROM Review r WHERE r.room.id IN :roomIds GROUP BY r.room.id")
    List<RoomRatingAggregate> findRatingAggregatesByRoomIds(@Param("roomIds") List<Long> roomIds);
} 