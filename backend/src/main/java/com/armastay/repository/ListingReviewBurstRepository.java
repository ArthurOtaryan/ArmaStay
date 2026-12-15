package com.armastay.repository;

import com.armastay.entity.ListingReviewBurst;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ListingReviewBurstRepository extends JpaRepository<ListingReviewBurst, Long> {

    List<ListingReviewBurst> findByStatusOrderByDetectedAtAsc(String status);
}
