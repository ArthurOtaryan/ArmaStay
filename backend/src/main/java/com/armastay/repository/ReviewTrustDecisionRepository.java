package com.armastay.repository;

import com.armastay.entity.ReviewTrustDecision;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface ReviewTrustDecisionRepository extends JpaRepository<ReviewTrustDecision, Long> {

    /** Oldest first: the last one of a review is in force. */
    List<ReviewTrustDecision> findByReviewIdInOrderByIdAsc(Collection<Long> reviewIds);
}
