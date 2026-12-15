package com.armastay.repository;

import com.armastay.entity.Favorite;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Every query is limited to one user: nobody reads or changes another person's favorites. */
public interface FavoriteRepository extends JpaRepository<Favorite, Long> {

    List<Favorite> findByUserIdOrderByCreatedAtDescIdDesc(Long userId);

    Optional<Favorite> findByUserIdAndRoomId(Long userId, Long roomId);

    Optional<Favorite> findByIdAndUserId(Long id, Long userId);

    List<Favorite> findByRoomIdIsNotNullAndSavedPriceIsNotNull();

    long countByUserId(Long userId);

    @Transactional
    @Modifying
    @Query("DELETE FROM Favorite f WHERE f.userId = :userId AND f.roomId = :roomId")
    int deleteByUserIdAndRoomId(@Param("userId") Long userId, @Param("roomId") Long roomId);

    /** Which of these listings the signed-in user has saved: one query for a whole page of cards (no N+1). */
    @Query("SELECT f.roomId FROM Favorite f, User u WHERE u.id = f.userId AND u.email = :email AND f.roomId IN :roomIds")
    Set<Long> findSavedRoomIds(@Param("email") String email, @Param("roomIds") Collection<Long> roomIds);
}
