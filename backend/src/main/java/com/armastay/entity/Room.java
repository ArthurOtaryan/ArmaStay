package com.armastay.entity;


import jakarta.persistence.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Data
@Entity
@Table(name = "rooms")
public class Room {


    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String roomType;
    private BigDecimal roomPrice;

    @Column(length = 512)
    private String roomPhotoUrl;

    @Column(length = 2000)
    private String roomDescription;
    
    // կոորդինատներ
    private String address;
    private String city;
    private Double latitude;
    private Double longitude;
    
    private int maxAdults;
    private int maxChildren;
    private int maxCapacity;

    /** CIS apartment size: 1 = однокомнатная … 4 = четырёхкомнатная. Not roomType. */
    @Column(name = "apartment_rooms", nullable = false)
    private int apartmentRooms = 1;
    
    private String hotelName;

    @Enumerated(EnumType.STRING)
    @Column(name = "property_kind", nullable = false, length = 20, columnDefinition = "VARCHAR(20)")
    private PropertyKind propertyKind = PropertyKind.HOTEL;

    @Enumerated(EnumType.STRING)
    @Column(name = "moderation_status", nullable = false, length = 20, columnDefinition = "VARCHAR(20)")
    private RoomModerationStatus moderationStatus = RoomModerationStatus.APPROVED;

    @Column(name = "moderation_note", length = 500)
    private String moderationNote;

    @Column(name = "check_in_time")
    private java.time.LocalTime checkInTime;

    @Column(name = "check_out_time")
    private java.time.LocalTime checkOutTime;

    @Column(name = "min_nights")
    private Integer minNights;

    @Enumerated(EnumType.STRING)
    @Column(name = "cancellation_policy", length = 16, columnDefinition = "VARCHAR(16)")
    private CancellationPolicy cancellationPolicy;

    @Column(name = "security_deposit", precision = 12, scale = 2)
    private BigDecimal securityDeposit;

    /** The host agreed to the event protection rules (full refund if the guest's event is cancelled, move if rescheduled). */
    @Column(name = "event_protection", nullable = false)
    private boolean eventProtection;

    /** Invented demo listing (dev profile only, see DemoHonestySeeder). */
    @Column(name = "is_demo", nullable = false)
    private boolean demo;

    /** First approval (TRU-2); null for listings approved before V39 (treated as approved all along). */
    @Column(name = "approved_at")
    private java.time.LocalDateTime approvedAt;

    @PrePersist
    void rememberFirstApproval() {
        if (approvedAt == null && moderationStatus == RoomModerationStatus.APPROVED) {
            approvedAt = java.time.LocalDateTime.now();
        }
    }

    /**
     * Average review score; null while there are no reviews. Written only by
     * RoomRepository.refreshRatingStats, so saving a listing never overwrites a fresher value.
     */
    @Column(name = "avg_rating", insertable = false, updatable = false)
    private Double avgRating;

    @Column(name = "review_count", nullable = false, insertable = false, updatable = false)
    private int reviewCount;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_id")
    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    private User owner;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "hotel_id")
    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    private Hotel hotel;

    @OneToMany(mappedBy = "room", fetch = FetchType.LAZY, cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("displayOrder ASC")
    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    private List<RoomImage> images = new ArrayList<>();
    
    @OneToMany(mappedBy = "room", fetch = FetchType.LAZY, cascade = CascadeType.ALL)
    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    private List<Booking> bookings = new ArrayList<>();

    @OneToMany(mappedBy = "room", fetch = FetchType.LAZY, cascade = CascadeType.ALL, orphanRemoval = true)
    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    private List<StayBlock> stayBlocks = new ArrayList<>();

    @OneToMany(mappedBy = "room", cascade = CascadeType.ALL)
    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    private List<Review> reviews;

    public void addImage(RoomImage image) {
        if (this.images == null) {
            this.images = new ArrayList<>();
        }
        this.images.add(image);
        image.setRoom(this);
    }

    /**
     * Keeps {@code roomPhotoUrl} in sync with the primary gallery image so existing
     * API clients that only read one photo keep working.
     */
    public void setPrimaryPhoto(String url, String cloudinaryPublicId) {
        if (url == null || url.isBlank()) {
            return;
        }
        if (this.images == null) {
            this.images = new ArrayList<>();
        }
        RoomImage primary = this.images.stream()
                .filter(RoomImage::isPrimary)
                .findFirst()
                .orElse(null);
        if (primary == null) {
            primary = new RoomImage();
            primary.setPrimary(true);
            primary.setDisplayOrder(this.images.size());
            addImage(primary);
        }
        primary.setUrl(url);
        primary.setCloudinaryPublicId(cloudinaryPublicId);
        this.roomPhotoUrl = url;
    }

    @Override
    public String toString() {
        return "Room{" +
                "id=" + id +
                ", roomType='" + roomType + '\'' +
                ", roomPrice=" + roomPrice +
                ", roomPhotoUrl='" + roomPhotoUrl + '\'' +
                ", roomDescription='" + roomDescription + '\'' +
                ", address='" + address + '\'' +
                ", city='" + city + '\'' +
                ", latitude=" + latitude +
                ", longitude=" + longitude +
                '}';
    }
}
