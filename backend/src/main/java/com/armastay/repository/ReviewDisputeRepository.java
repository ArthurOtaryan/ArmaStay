package com.armastay.repository;

import com.armastay.entity.ReviewDispute;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ReviewDisputeRepository extends JpaRepository<ReviewDispute, Long> {

    List<ReviewDispute> findByRoomId(Long roomId);

    Optional<ReviewDispute> findByReviewId(Long reviewId);

    long countByRoomIdAndCreatedAtAfter(Long roomId, LocalDateTime after);

    List<ReviewDispute> findByStatusOrderByCreatedAtAsc(String status);
}
