package com.armastay.entity;

import com.armastay.honesty.ClaimStatus;
import com.armastay.honesty.HonestyAspect;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * One promised aspect of a honesty report, as a row search can filter on (CON-1). Rewritten by HonestyReportService
 * with every saved report. Guests may only be shown rows whose report is PUBLISHED.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "listing_honesty_aspects")
@IdClass(ListingHonestyAspect.Key.class)
public class ListingHonestyAspect {

    @Id
    @Column(name = "room_id", nullable = false)
    private Long roomId;

    @Id
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30, columnDefinition = "VARCHAR(30)")
    private HonestyAspect aspect;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, columnDefinition = "VARCHAR(20)")
    private ClaimStatus status;

    @Column(nullable = false)
    private int supporting;

    @Column(nullable = false)
    private int contradicting;

    /** CONTRADICTED and not dismissed by an admin: the flag guests see once the report is published. */
    @Column(name = "guest_flag", nullable = false)
    private boolean guestFlag;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Key implements Serializable {
        private Long roomId;
        private HonestyAspect aspect;
    }
}
