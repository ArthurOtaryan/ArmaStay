package com.armastay.dto;


import com.fasterxml.jackson.annotation.JsonInclude;
import com.armastay.entity.CancellationPolicy;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.RoomModerationStatus;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class RoomDTO {

    private Long id;
    private String roomType;
    private BigDecimal roomPrice;
    private String roomPhotoUrl;
    private String roomDescription;
    private String address;
    private String city;
    private String marz;
    private List<String> stayTags;
    private Double latitude;
    private Double longitude;
    

    private int maxAdults;
    private int maxChildren;
    /** CIS apartment size: 1 = однокомнатная … 4 = четырёхкомнатная. Not roomType. */
    private int apartmentRooms;

    private String hotelName;
    private Long hotelId;
    private List<RoomDTO> siblingRooms;
    private PropertyKind propertyKind;
    private LocalTime checkInTime;
    private LocalTime checkOutTime;
    private Integer minNights;
    private CancellationPolicy cancellationPolicy;
    private BigDecimal securityDeposit;
    private List<BookingDTO> bookings;
    private List<StayBlockDTO> stayBlocks;

    private Double avgRating;
    private Long reviewCount;
    /** Search only, for a listing without reviews: its town's average (null when the town has no reviews). Never its own rating. */
    private Double townRating;
    /** The host agreed to the event protection rules (EVP-3). */
    private boolean eventProtection;
    /** Badge "Checked by guests" in search (PRD-1, HonestRank.badge): published honesty data only. */
    private boolean guestChecked;
    /** Saved by the signed-in user (07f); false for a visitor, null when favorites are turned off. */
    @com.fasterxml.jackson.annotation.JsonProperty("isFavorite")
    private Boolean favorite;
    /** Distance from nearCity center when proximity search is used. */
    private Double distanceKm;

    private RoomModerationStatus moderationStatus;
    private String moderationNote;
    private List<RoomImageDTO> images;
    private Long ownerId;
    private String ownerEmail;
    private String ownerFirstName;
    private String ownerLastName;
    /** Next confirmed arrival for the owner of this listing. Not set on public cards. */
    private LocalDate nextCheckIn;
    /** Unread guest messages on this listing. Not set on public cards. */
    private Long unreadMessages;
    /** Ticked amenities in catalog order (AMN); null when not loaded for this view. */
    private List<AmenityDTO> amenities;
    /** Admin moderation card only: what the host changed in the amenities since the last approval. */
    private java.util.Map<String, Object> amenityChanges;
}
