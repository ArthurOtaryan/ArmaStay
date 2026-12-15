package com.armastay.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * A route of several stays at different listings, held and paid as one unit (RTE). Invariant after the saga:
 * either every leg is CONFIRMED or none is, and then the money is returned.
 */
@Data
@Entity
@Table(name = "itineraries")
public class Itinerary {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "guest_id", nullable = false)
    private Long guestId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, columnDefinition = "VARCHAR(20)")
    private ItineraryStatus status = ItineraryStatus.DRAFT;

    @Column(nullable = false)
    private int adults;

    @Column(nullable = false)
    private int children;

    @Column(name = "total_price", precision = 10, scale = 2)
    private BigDecimal totalPrice;

    /** One PaymentIntent for the whole route. */
    @Column(name = "payment_intent_id", length = 100, unique = true)
    private String paymentIntentId;

    @Column(name = "hold_expires_at")
    private LocalDateTime holdExpiresAt;

    @Column(name = "failure_reason", length = 500)
    private String failureReason;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @OneToMany(mappedBy = "itinerary", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("seq ASC")
    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    private List<ItineraryLeg> legs = new ArrayList<>();

    public void addLeg(ItineraryLeg leg) {
        leg.setItinerary(this);
        legs.add(leg);
    }

    @PreUpdate
    void touch() {
        updatedAt = LocalDateTime.now();
    }
}
