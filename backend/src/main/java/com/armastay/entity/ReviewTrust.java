package com.armastay.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Weight of one review in the honesty check and why (TRU-1). The reasons are for admins only. */
@Data
@Entity
@Table(name = "review_trust")
public class ReviewTrust {

    @Id
    @Column(name = "review_id")
    private Long reviewId;

    @Column(nullable = false, precision = 4, scale = 3)
    private BigDecimal weight;

    /** The weight without the new-account and first-stay factors. Only on a freshly computed row, never stored. */
    @jakarta.persistence.Transient
    private BigDecimal weightIfNotNew;

    /** The smallest review id of the linked group; the review's own id when it is independent. */
    @Column(name = "cluster_id", nullable = false)
    private Long clusterId;

    /** Names of com.armastay.trust.TrustFlag. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "JSON")
    private List<String> flags;

    @Column(name = "computed_at", nullable = false)
    private LocalDateTime computedAt;
}
