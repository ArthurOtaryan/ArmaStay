package com.armastay.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** The computed honesty report of one listing (statuses per promise in report_json). */
@Data
@Entity
@Table(name = "listing_honesty_reports")
public class ListingHonestyReport {

    @Id
    @Column(name = "room_id")
    private Long roomId;

    /** 0..100, null when fewer than two promises have enough reviews. */
    @Column(name = "honesty_index", columnDefinition = "TINYINT")
    private Integer honestyIndex;

    @Column(name = "report_json", nullable = false, columnDefinition = "TEXT")
    private String reportJson;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, columnDefinition = "VARCHAR(20)")
    private HonestyReportStatus status = HonestyReportStatus.DRAFT_FOR_HOST;

    @Column(name = "host_notified_at")
    private LocalDateTime hostNotifiedAt;

    @Column(name = "publish_after")
    private LocalDate publishAfter;

    /** A flag was taken away only because its guests are new: an admin has to look at it (TRU-6). */
    @Column(name = "newcomer_check", nullable = false)
    private boolean newcomerCheck;

    @Column(name = "generated_at", nullable = false)
    private LocalDateTime generatedAt;
}
