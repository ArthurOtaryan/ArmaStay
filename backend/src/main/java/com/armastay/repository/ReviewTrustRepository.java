package com.armastay.repository;

import com.armastay.entity.ReviewTrust;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ReviewTrustRepository extends JpaRepository<ReviewTrust, Long> {

    @Query("SELECT t FROM ReviewTrust t, Review r WHERE r.id = t.reviewId AND r.room.id = :roomId")
    List<ReviewTrust> findByRoomId(@Param("roomId") Long roomId);

    @Query("SELECT t FROM ReviewTrust t, Review r WHERE r.id = t.reviewId AND r.room.id IN :roomIds")
    List<ReviewTrust> findByRoomIds(@Param("roomIds") java.util.Collection<Long> roomIds);
}
