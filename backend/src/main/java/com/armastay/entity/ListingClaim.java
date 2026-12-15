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

/** A checkable promise from the listing description, with the exact text it was read from. */
@Data
@Entity
@Table(name = "listing_claims")
public class ListingClaim {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "room_id", nullable = false)
    private Long roomId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30, columnDefinition = "VARCHAR(30)")
    private HonestyAspect aspect;

    @Column(name = "claim_text", nullable = false, length = 300)
    private String claimText;

    @Column(name = "source_quote", nullable = false, length = 500)
    private String sourceQuote;

    @Column(name = "description_hash", nullable = false, length = 64, columnDefinition = "CHAR(64)")
    private String descriptionHash;

    @Column(length = 100)
    private String model;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
