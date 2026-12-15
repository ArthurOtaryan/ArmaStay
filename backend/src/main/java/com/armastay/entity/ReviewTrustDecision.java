package com.armastay.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

import java.time.LocalDateTime;

/** Journal entry: an admin decided whether a review counts in the honesty check (TRU-4). Never updated. */
@Data
@Entity
@Table(name = "review_trust_decisions")
public class ReviewTrustDecision {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "review_id", nullable = false)
    private Long reviewId;

    @Column(nullable = false)
    private boolean counts;

    @Column(nullable = false, length = 500)
    private String reason;

    @Column(name = "admin_id")
    private Long adminId;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
}
