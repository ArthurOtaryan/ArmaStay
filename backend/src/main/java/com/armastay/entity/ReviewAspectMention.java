package com.armastay.entity;

import com.armastay.honesty.HonestyAspect;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Data;

import java.time.LocalDateTime;

/** What one review says about one aspect, with the exact quote. Tagged once per review text (review_hash). */
@Data
@Entity
@Table(name = "review_aspect_mentions")
public class ReviewAspectMention {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "review_id", nullable = false)
    private Long reviewId;

    @Column(name = "room_id", nullable = false)
    private Long roomId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30, columnDefinition = "VARCHAR(30)")
    private HonestyAspect aspect;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, columnDefinition = "VARCHAR(20)")
    private MentionStance stance;

    @Column(nullable = false, length = 500)
    private String quote;

    @Column(name = "review_hash", nullable = false, length = 64, columnDefinition = "CHAR(64)")
    private String reviewHash;

    @Column(length = 100)
    private String model;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
