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

/**
 * One protected booking whose event was cancelled or rescheduled. Money is moved only by code that reads and updates
 * this row under a lock (status and refund_id), so a repeated run never refunds twice. One case per booking.
 */
@Data
@Entity
@Table(name = "event_protection_cases")
public class EventProtectionCase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "booking_id", nullable = false, unique = true)
    private Long bookingId;

    @Column(name = "event_id", nullable = false)
    private Long eventId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, columnDefinition = "VARCHAR(20)")
    private ProtectionCaseKind kind;

    /** JSON list of {@link ProtectionChoice} names offered to the guest. */
    @Column(name = "offered_options", nullable = false, length = 200)
    private String offeredOptions;

    @Enumerated(EnumType.STRING)
    @Column(name = "guest_choice", length = 10, columnDefinition = "VARCHAR(10)")
    private ProtectionChoice guestChoice;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, columnDefinition = "VARCHAR(20)")
    private ProtectionCaseStatus status = ProtectionCaseStatus.OFFERED;

    @Column(name = "decide_by", nullable = false)
    private LocalDate decideBy;

    @Column(name = "refund_id", length = 100)
    private String refundId;

    @Column(name = "refund_amount", precision = 10, scale = 2)
    private BigDecimal refundAmount;

    @Column(name = "new_check_in")
    private LocalDate newCheckIn;

    @Column(name = "new_check_out")
    private LocalDate newCheckOut;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "last_error", length = 500)
    private String lastError;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
