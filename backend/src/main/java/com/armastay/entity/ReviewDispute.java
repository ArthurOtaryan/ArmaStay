package com.armastay.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

import java.time.LocalDateTime;

/** A host disputes one review that takes part in a flag (TRU-4). */
@Data
@Entity
@Table(name = "review_disputes")
public class ReviewDispute {

    public static final String OPEN = "OPEN";
    public static final String COUNTED = "COUNTED";
    public static final String EXCLUDED = "EXCLUDED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "room_id", nullable = false)
    private Long roomId;

    @Column(name = "review_id", nullable = false, unique = true)
    private Long reviewId;

    @Column(name = "host_id")
    private Long hostId;

    @Column(nullable = false, length = 500)
    private String text;

    @Column(nullable = false, length = 10)
    private String status = OPEN;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "decided_at")
    private LocalDateTime decidedAt;

    @Column(length = 500)
    private String reason;
}
