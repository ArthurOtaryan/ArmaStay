package com.armastay.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.ToString;

import java.time.LocalDateTime;

/** Salted hashes of one booking (TRU-1). Compared with each other only, never shown to anyone, never logged. */
@Data
@Entity
@Table(name = "booking_signals")
public class BookingSignal {

    @Id
    @Column(name = "booking_id")
    private Long bookingId;

    @ToString.Exclude
    @Column(name = "ip_hash", columnDefinition = "CHAR(64)")
    private String ipHash;

    @ToString.Exclude
    @Column(name = "device_hash", columnDefinition = "CHAR(64)")
    private String deviceHash;

    @ToString.Exclude
    @Column(name = "card_fingerprint", columnDefinition = "CHAR(64)")
    private String cardFingerprint;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
}
