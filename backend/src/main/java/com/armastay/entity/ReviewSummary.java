package com.armastay.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

import java.time.LocalDateTime;

/** Summary of one listing's reviews: {"praised":[{"en","ru","hy"}...],"complaints":[...]} as JSON text. */
@Data
@Entity
@Table(name = "review_summaries")
public class ReviewSummary {

    @Id
    @Column(name = "room_id")
    private Long roomId;

    @Column(name = "summary_json", nullable = false, columnDefinition = "TEXT")
    private String summaryJson;

    @Column(name = "review_count", nullable = false)
    private Integer reviewCount;

    @Column(length = 100)
    private String model;

    @Column(name = "generated_at", nullable = false)
    private LocalDateTime generatedAt;
}
