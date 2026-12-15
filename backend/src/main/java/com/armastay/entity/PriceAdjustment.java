package com.armastay.entity;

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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** One night of one listing: the suggested event price and what the host decided. */
@Data
@Entity
@Table(name = "price_adjustments")
public class PriceAdjustment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "room_id", nullable = false)
    private Long roomId;

    @Column(name = "stay_date", nullable = false)
    private LocalDate stayDate;

    @Column(name = "base_price", nullable = false, precision = 19, scale = 2)
    private BigDecimal basePrice;

    @Column(nullable = false, precision = 4, scale = 2)
    private BigDecimal multiplier;

    @Column(name = "suggested_price", nullable = false, precision = 19, scale = 2)
    private BigDecimal suggestedPrice;

    /** English template text; the API builds the guest-language version from the fields. */
    @Column(name = "reason_text", length = 500)
    private String reasonText;

    @Column(name = "event_id")
    private Long eventId;

    @Column(name = "event_km")
    private Double eventKm;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, columnDefinition = "VARCHAR(20)")
    private PriceAdjustmentStatus status = PriceAdjustmentStatus.SUGGESTED;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "decided_at")
    private LocalDateTime decidedAt;

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
