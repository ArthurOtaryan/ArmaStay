package com.armastay.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** An unusual wave of bad reviews of one listing (TRU-4); the last wave only. */
@Data
@Entity
@Table(name = "listing_review_bursts")
public class ListingReviewBurst {

    public static final String OPEN = "OPEN";
    public static final String CLOSED = "CLOSED";

    @Id
    @Column(name = "room_id")
    private Long roomId;

    @Column(nullable = false, length = 10)
    private String status = OPEN;

    @Column(name = "window_start", nullable = false)
    private LocalDateTime windowStart;

    @Column(name = "negative_count", nullable = false)
    private int negativeCount;

    @Column(name = "usual_count", nullable = false, precision = 6, scale = 2)
    private BigDecimal usualCount;

    @Column(name = "detected_at", nullable = false)
    private LocalDateTime detectedAt;

    @Column(name = "closed_at")
    private LocalDateTime closedAt;

    @Column(name = "closed_by")
    private Long closedBy;

    @Column(length = 500)
    private String note;

    public boolean isOpen() {
        return OPEN.equals(status);
    }
}
