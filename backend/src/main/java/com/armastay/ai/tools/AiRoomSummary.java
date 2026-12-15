package com.armastay.ai.tools;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.armastay.entity.PropertyKind;
import lombok.Data;

import java.math.BigDecimal;

@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class AiRoomSummary {

    private Long id;
    private String roomType;
    private PropertyKind propertyKind;
    private Integer apartmentRooms;
    private BigDecimal roomPrice;
    private String city;
    private String marz;
    private java.util.List<String> stayTags;
    private String address;
    private String hotelName;
    private Integer maxAdults;
    private Integer maxChildren;
    private Double avgRating;
    private Long reviewCount;
    private String roomDescription;
    private String pagePath;
    /** Ticked amenity codes (AMN-5), so the chat can say why a listing fits "with parking". */
    private java.util.List<String> amenities;
    /** roomPrice × nights when stay dates are known. */
    private BigDecimal estimatedStayTotal;
    private Long nights;
    /** Km from nearCity center when proximity search was used. */
    private Double distanceKm;
    /** true when the listing has event protection; absent otherwise. */
    private Boolean eventProtection;
    /** Why this listing fits (CON-3); only when the guest asked for checked conditions or searches around an event. */
    private ConciergeEvidenceService.Evidence evidence;
    /** Published contradictions between the host's promises and the reviews. */
    private java.util.List<ConciergeEvidenceService.Flag> honestyFlags;
    /** Price traffic light for the stay dates (dated searches and get_room_by_id with dates). */
    private com.armastay.pricing.PriceFairnessService.Light priceFairness;
}
