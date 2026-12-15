package com.armastay.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.armastay.entity.PropertyKind;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * A card of "My favorites". When the listing is not available to guests, title, city and photo come from the snapshot
 * (never from unmoderated edits) and there is no price, rating or change.
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class FavoriteDTO {

    /** kind: FLAG or CONFIRMED; text is ready for the interface language. */
    public record Change(String kind, String aspect, String text) {
    }

    private Long id;
    /** Null when the listing was deleted. */
    private Long roomId;
    private boolean available;
    private String title;
    private String city;
    private String photoUrl;
    private String roomType;
    private PropertyKind propertyKind;
    private Integer apartmentRooms;
    private BigDecimal price;
    private Double avgRating;
    private Long reviewCount;
    private Integer honestyIndex;
    private String note;
    private LocalDateTime savedAt;
    private BigDecimal savedPrice;
    private Integer savedHonestyIndex;
    private BigDecimal priceDrop;
    private List<Change> changes;
}
