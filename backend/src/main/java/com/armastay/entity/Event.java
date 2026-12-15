package com.armastay.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * A concert, festival or match in Armenia. Created by the LLM extractor or an admin;
 * guests and hosts only ever see APPROVED events.
 */
@Data
@Entity
@Table(name = "events")
public class Event {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String title;

    /** Lower-case title without punctuation; with starts_on and city it identifies a duplicate. */
    @Column(name = "title_normalized", nullable = false)
    private String titleNormalized;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, columnDefinition = "VARCHAR(20)")
    private EventCategory category;

    @Column(name = "starts_on", nullable = false)
    private LocalDate startsOn;

    @Column(name = "ends_on", nullable = false)
    private LocalDate endsOn;

    @Column(nullable = false)
    private String city;

    @Column(name = "venue_name")
    private String venueName;

    private Double latitude;
    private Double longitude;

    @Column(name = "venue_approximate", nullable = false)
    private boolean venueApproximate;

    @Column(name = "expected_attendance")
    private Integer expectedAttendance;

    @Enumerated(EnumType.STRING)
    @Column(name = "audience_scope", nullable = false, length = 20, columnDefinition = "VARCHAR(20)")
    private AudienceScope audienceScope = AudienceScope.LOCAL;

    @Column(nullable = false, columnDefinition = "TINYINT")
    private Integer popularity = 1;

    @Column(name = "extraction_confidence", precision = 3, scale = 2)
    private BigDecimal extractionConfidence;

    @Column(name = "popularity_reason", length = 500)
    private String popularityReason;

    @Column(name = "source_name")
    private String sourceName;

    @Column(name = "source_url", length = 1000)
    private String sourceUrl;

    @Column(name = "source_excerpt", columnDefinition = "TEXT")
    private String sourceExcerpt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, columnDefinition = "VARCHAR(20)")
    private EventStatus status = EventStatus.PENDING_REVIEW;

    @Column(name = "is_demo", nullable = false)
    private boolean demo;

    /** Dates before the first reschedule (null if never rescheduled). */
    @Column(name = "original_starts_on")
    private LocalDate originalStartsOn;

    @Column(name = "original_ends_on")
    private LocalDate originalEndsOn;

    /** Who cancelled or rescheduled the event, when and why (an admin; never the collector). */
    @Column(name = "status_changed_at")
    private LocalDateTime statusChangedAt;

    @Column(name = "status_changed_by")
    private Long statusChangedBy;

    @Column(name = "status_reason", length = 500)
    private String statusReason;

    /** The collector stopped seeing this approved event at its source on this date: a hint for the admin only. */
    @Column(name = "missing_from_source_since")
    private LocalDate missingFromSourceSince;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
