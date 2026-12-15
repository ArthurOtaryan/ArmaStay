package com.armastay.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

import java.time.LocalDateTime;

/** Marks a review text as tagged (review_hash), so the model is not asked about it again. */
@Data
@Entity
@Table(name = "review_tagging_state")
public class ReviewTaggingState {

    @Id
    @Column(name = "review_id")
    private Long reviewId;

    @Column(name = "room_id", nullable = false)
    private Long roomId;

    @Column(name = "review_hash", nullable = false, length = 64, columnDefinition = "CHAR(64)")
    private String reviewHash;

    @Column(name = "mention_count", nullable = false)
    private Integer mentionCount;

    @Column(length = 100)
    private String model;

    @Column(name = "tagged_at", nullable = false)
    private LocalDateTime taggedAt;
}
