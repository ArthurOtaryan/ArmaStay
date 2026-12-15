package com.armastay.dto;

import com.armastay.entity.PropertyKind;
import com.armastay.entity.StayTag;
import com.armastay.honesty.HonestyAspect;
import lombok.Data;
import org.springframework.data.domain.Sort;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Data
public class RoomSearchCriteria {

    /** Server-side only (favorites in the chat): look among these listings. Never read from a request or the model. */
    private List<Long> roomIds;
    private String city;
    private String roomType;
    /** Set by RoomSearchValidator when roomType equals a stored type: search uses = instead of LIKE. */
    private boolean roomTypeExact;
    /** HOTEL, HOUSE, or null for both. */
    private PropertyKind propertyKind;
    /** Exact apartment size 1–4 (однокомнатная … четырёхкомнатная). Not roomType. */
    private Integer apartmentRooms;
    private BigDecimal minRoomPrice;
    private BigDecimal maxRoomPrice;
    private RoomPriceOperator minRoomPriceOperator = RoomPriceOperator.GTE;
    private RoomPriceOperator maxRoomPriceOperator = RoomPriceOperator.LTE;
    /** Total budget for the whole stay; converted to maxRoomPrice using nights when dates are set. */
    private BigDecimal totalBudget;
    private Double minAvgRating;
    private RatingOperator ratingOperator = RatingOperator.GTE;
    private Integer minMaxAdults;
    private Integer minMaxChildren;
    /** true: only listings whose host turned on event protection (EVP-3). */
    private Boolean eventProtection;
    /** Amenity codes (AMN-4); a listing must have every one of them ("AND"). */
    private List<String> amenities;
    /** Only listings whose PUBLISHED honesty report confirms every one of these aspects (CON-1); no report = no match. */
    private List<HonestyAspect> confirmedAspects;
    /**
     * Leave out listings whose published report contradicts a requested aspect: one of confirmedAspects, or the aspect a
     * requested amenity promises (air conditioning ticked, guests write about heat). On by default in the chat.
     */
    private boolean excludeContradicted;
    /** Only GREEN listings of the price traffic light; without dates the base price is compared with similar listings. */
    private boolean fairPriceOnly;
    private LocalDate checkInDate;
    private LocalDate checkOutDate;
    /** Search rooms within radiusKm of this city's center (not an exact city filter). */
    private String nearCity;
    /** Search around this approved event's venue; dates default to the event's days. */
    private Long nearEventId;
    private Double radiusKm;
    /** Resolved by validator from nearCity. */
    private Double nearLatitude;
    private Double nearLongitude;
    /** Armenian province, e.g. Kotayk. */
    private String marz;
    /** Lake / ski / spa / wine / monastery / city stay intent. */
    private StayTag stayTag;
    /** Resolved city names for marz/stayTag when exact city is empty. */
    private List<String> cityIn;
    private RoomSearchSortBy sortBy = RoomSearchSortBy.ID;
    private Sort.Direction sortDirection = Sort.Direction.DESC;
    private Integer limit = 10;
    private Integer page = 0;
    /** Do not broaden an exact location request such as "only in Abovyan". */
    private boolean strictLocation;
}
