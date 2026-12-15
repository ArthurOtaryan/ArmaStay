package com.armastay.repository;

import com.armastay.entity.ReviewAspectMention;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ReviewAspectMentionRepository extends JpaRepository<ReviewAspectMention, Long> {

    List<ReviewAspectMention> findByRoomId(Long roomId);

    List<ReviewAspectMention> findByReviewId(Long reviewId);

    void deleteByReviewId(Long reviewId);
}
