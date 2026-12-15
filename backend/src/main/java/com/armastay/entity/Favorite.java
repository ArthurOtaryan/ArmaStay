package com.armastay.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

/** A listing a guest saved, with a snapshot of what the guest saw then (FAV-1). */
@Data
@Entity
@Table(name = "favorites")
public class Favorite {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** Null after the listing was deleted; the snapshot still shows the card. */
    @Column(name = "room_id")
    private Long roomId;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(length = 200)
    private String note;

    @Column(name = "saved_title")
    private String savedTitle;

    @Column(name = "saved_city")
    private String savedCity;

    @Column(name = "saved_photo_url")
    private String savedPhotoUrl;

    @Column(name = "saved_price", precision = 19, scale = 2)
    private BigDecimal savedPrice;

    /** Last price announced to the guest by the price-drop email; null until the first one. */
    @Column(name = "alerted_price", precision = 19, scale = 2)
    private BigDecimal alertedPrice;

    @Column(name = "saved_honesty_index", columnDefinition = "TINYINT")
    private Integer savedHonestyIndex;

    /** Honesty aspect → claim status, or FLAG for a contradiction guests could see; only from a published report. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "saved_aspects", nullable = false, columnDefinition = "JSON")
    private Map<String, String> savedAspects = Map.of();
}
