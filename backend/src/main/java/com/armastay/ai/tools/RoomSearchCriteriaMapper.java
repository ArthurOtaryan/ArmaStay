package com.armastay.ai.tools;

import com.armastay.ai.config.AiProperties;
import com.armastay.ai.support.StayBudgetCalculator;
import com.armastay.dto.RoomDTO;
import com.armastay.dto.RoomSearchCriteria;
import com.armastay.dto.RoomSearchSortBy;
import com.armastay.dto.RoomPriceOperator;
import com.armastay.dto.RatingOperator;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.StayTag;
import com.armastay.exception.OurException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
public class RoomSearchCriteriaMapper {

    @Autowired
    private AiProperties aiProperties;

    /** Off = the chat as it was before task 07. */
    @org.springframework.beans.factory.annotation.Value("${concierge.enabled:true}")
    private boolean conciergeEnabled = true;

    public RoomSearchCriteria fromArguments(Map<String, Object> arguments) {
        RoomSearchCriteria criteria = new RoomSearchCriteria();
        criteria.setCity(readString(arguments, "city"));
        criteria.setCityIn(readStringList(arguments, "cityIn"));
        criteria.setNearCity(readString(arguments, "nearCity"));
        Integer nearEventId = readInteger(arguments, "nearEventId");
        criteria.setNearEventId(nearEventId == null ? null : nearEventId.longValue());
        criteria.setRadiusKm(readDouble(arguments, "radiusKm"));
        criteria.setMarz(readString(arguments, "marz"));
        criteria.setStayTag(readStayTag(arguments));
        criteria.setPropertyKind(readPropertyKind(arguments));
        criteria.setRoomType(readString(arguments, "roomType"));
        criteria.setApartmentRooms(readInteger(arguments, "apartmentRooms"));
        criteria.setMaxRoomPrice(readBigDecimal(arguments, "maxRoomPrice"));
        criteria.setMinRoomPrice(readBigDecimal(arguments, "minRoomPrice"));
        criteria.setMinRoomPriceOperator(readPriceOperator(arguments, "minPriceOperator", RoomPriceOperator.GTE));
        criteria.setMaxRoomPriceOperator(readPriceOperator(arguments, "maxPriceOperator", RoomPriceOperator.LTE));
        criteria.setTotalBudget(readBigDecimal(arguments, "totalBudget"));
        criteria.setMinAvgRating(readDouble(arguments, "minAvgRating"));
        criteria.setRatingOperator(readRatingOperator(arguments));
        criteria.setMinMaxAdults(readInteger(arguments, "minMaxAdults"));
        criteria.setCheckInDate(readDate(arguments, "checkInDate"));
        criteria.setCheckOutDate(readDate(arguments, "checkOutDate"));
        criteria.setSortBy(readSortBy(arguments.get("sortBy")));
        criteria.setSortDirection(readSortDirection(arguments.get("sortDirection")));
        criteria.setLimit(readInteger(arguments, "limit"));
        criteria.setPage(readInteger(arguments, "page"));
        criteria.setStrictLocation(readBoolean(arguments, "strictLocation"));
        criteria.setAmenities(readAmenities(arguments));
        if (conciergeEnabled) {
            criteria.setConfirmedAspects(readAspects(arguments));
            // On unless the caller turns it off: the chat must not offer what guests have disproved (CON-1).
            criteria.setExcludeContradicted(arguments.get("excludeContradicted") == null || readBoolean(arguments, "excludeContradicted"));
            criteria.setFairPriceOnly(readBoolean(arguments, "fairPriceOnly"));
            criteria.setEventProtection(readBoolean(arguments, "eventProtection") ? Boolean.TRUE : null);
        }

        if (readBoolean(arguments, "goodRating") && criteria.getMinAvgRating() == null) {
            criteria.setMinAvgRating(aiProperties.getDefaultMinAvgRating());
        }

        if (criteria.getMinAvgRating() != null && criteria.getSortBy() == null) {
            criteria.setSortBy(RoomSearchSortBy.AVG_RATING);
            criteria.setSortDirection(Sort.Direction.DESC);
        }

        applyTotalBudgetAsNightlyCap(criteria);
        return criteria;
    }

    private RoomPriceOperator readPriceOperator(Map<String, Object> arguments, String key, RoomPriceOperator fallback) {
        String value = readString(arguments, key);
        if (value == null) return fallback;
        try {
            return RoomPriceOperator.valueOf(value.toUpperCase());
        } catch (IllegalArgumentException exception) {
            throw new AiToolValidationException("Invalid price comparison operator for " + key);
        }
    }

    private RatingOperator readRatingOperator(Map<String, Object> arguments) {
        String value = readString(arguments, "ratingOperator");
        if (value == null) {
            return RatingOperator.GTE;
        }
        try {
            return RatingOperator.valueOf(value.toUpperCase());
        } catch (IllegalArgumentException exception) {
            throw new AiToolValidationException("Invalid rating comparison operator");
        }
    }

    private void applyTotalBudgetAsNightlyCap(RoomSearchCriteria criteria) {
        if (criteria.getTotalBudget() == null
                || criteria.getCheckInDate() == null
                || criteria.getCheckOutDate() == null) {
            return;
        }
        if (criteria.getTotalBudget().compareTo(BigDecimal.ZERO) < 0) {
            throw new AiToolValidationException("totalBudget must be greater than or equal to 0");
        }

        BigDecimal nightlyCap = StayBudgetCalculator.nightlyCap(
                criteria.getTotalBudget(),
                criteria.getCheckInDate(),
                criteria.getCheckOutDate()
        );
        if (nightlyCap == null) {
            return;
        }
        if (criteria.getMaxRoomPrice() == null || nightlyCap.compareTo(criteria.getMaxRoomPrice()) < 0) {
            criteria.setMaxRoomPrice(nightlyCap);
        }
    }

    private String readString(Map<String, Object> arguments, String key) {
        Object value = arguments.get(key);
        if (value == null) {
            return null;
        }
        String text = value.toString().trim();
        return text.isEmpty() ? null : text;
    }

    /** ["WIFI","PARKING"] or "WIFI,PARKING"; an unknown code is a validation error the model can correct. */
    private List<String> readAmenities(Map<String, Object> arguments) {
        Object value = arguments.get("amenities");
        if (value == null) {
            return null;
        }
        String joined = value instanceof java.util.Collection<?> collection
                ? collection.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","))
                : value.toString();
        try {
            List<String> codes = com.armastay.amenities.AmenityCatalog.shared().parseCodes(joined);
            return codes.isEmpty() ? null : codes;
        } catch (IllegalArgumentException exception) {
            throw new AiToolValidationException(exception.getMessage() + ". Use amenity codes such as WIFI, AIR_CONDITIONING, PARKING.");
        }
    }

    /** ["NOISE"] or "NOISE,WIFI"; an unknown aspect is a validation error the model can correct. */
    private List<com.armastay.honesty.HonestyAspect> readAspects(Map<String, Object> arguments) {
        Object value = arguments.get("confirmedAspects");
        if (value == null) {
            return null;
        }
        String joined = value instanceof java.util.Collection<?> collection
                ? collection.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","))
                : value.toString();
        try {
            List<com.armastay.honesty.HonestyAspect> aspects =
                    com.armastay.honesty.HonestyAspect.parseList(joined);
            return aspects.isEmpty() ? null : aspects;
        } catch (IllegalArgumentException exception) {
            throw new AiToolValidationException(exception.getMessage());
        }
    }

    private StayTag readStayTag(Map<String, Object> arguments) {
        String value = readString(arguments, "stayTag");
        try {
            return StayTag.fromParam(value);
        } catch (IllegalArgumentException exception) {
            throw new AiToolValidationException(exception.getMessage());
        }
    }

    private PropertyKind readPropertyKind(Map<String, Object> arguments) {
        String value = readString(arguments, "propertyKind");
        try {
            return PropertyKind.fromSearchParam(value);
        } catch (IllegalArgumentException exception) {
            throw new AiToolValidationException("propertyKind must be HOTEL or HOUSE");
        }
    }

    private Integer readInteger(Map<String, Object> arguments, String key) {
        Object value = arguments.get(key);
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        try {
            return Integer.parseInt(value.toString().trim());
        } catch (NumberFormatException exception) {
            throw new AiToolValidationException("Invalid integer value for " + key);
        }
    }

    private List<String> readStringList(Map<String, Object> arguments, String key) {
        Object value = arguments.get(key);
        if (value == null) {
            return null;
        }
        List<String> result = new ArrayList<>();
        if (value instanceof List<?> list) {
            for (Object item : list) {
                if (item != null && !item.toString().isBlank()) {
                    result.add(item.toString().trim());
                }
            }
        } else if (!value.toString().isBlank()) {
            result.add(value.toString().trim());
        }
        return result.isEmpty() ? null : result;
    }

    private Double readDouble(Map<String, Object> arguments, String key) {
        Object value = arguments.get(key);
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        try {
            return Double.parseDouble(value.toString().trim());
        } catch (NumberFormatException exception) {
            throw new AiToolValidationException("Invalid number value for " + key);
        }
    }

    private BigDecimal readBigDecimal(Map<String, Object> arguments, String key) {
        Object value = arguments.get(key);
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return BigDecimal.valueOf(number.doubleValue());
        }
        try {
            return new BigDecimal(value.toString().trim());
        } catch (NumberFormatException exception) {
            throw new AiToolValidationException("Invalid decimal value for " + key);
        }
    }

    private LocalDate readDate(Map<String, Object> arguments, String key) {
        String value = readString(arguments, key);
        if (value == null) {
            return null;
        }
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException exception) {
            throw new AiToolValidationException("Invalid date format for " + key + ". Use YYYY-MM-DD");
        }
    }

    private Boolean readBoolean(Map<String, Object> arguments, String key) {
        Object value = arguments.get(key);
        if (value == null) {
            return false;
        }
        if (value instanceof Boolean bool) {
            return bool;
        }
        return Boolean.parseBoolean(value.toString().trim());
    }

    private RoomSearchSortBy readSortBy(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return RoomSearchSortBy.valueOf(value.toString().trim().toUpperCase());
        } catch (IllegalArgumentException exception) {
            throw new AiToolValidationException("Invalid sortBy value");
        }
    }

    private Sort.Direction readSortDirection(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return Sort.Direction.fromString(value.toString().trim().toUpperCase());
        } catch (IllegalArgumentException exception) {
            throw new AiToolValidationException("Invalid sortDirection value");
        }
    }

    /** An optional date argument (yyyy-MM-dd); null when absent. */
    public LocalDate readOptionalDate(Map<String, Object> arguments, String key) {
        return readDate(arguments, key);
    }

    public Integer readOptionalInteger(Map<String, Object> arguments, String key) {
        return readInteger(arguments, key);
    }

    public Long readRoomId(Map<String, Object> arguments) {
        Integer roomId = readInteger(arguments, "roomId");
        if (roomId == null || roomId < 1) {
            throw new AiToolValidationException("roomId must be a positive integer");
        }
        return roomId.longValue();
    }

    public AiRoomSummary toSummary(RoomDTO roomDTO) {
        return toSummary(roomDTO, null, null);
    }

    public AiRoomSummary toSummary(RoomDTO roomDTO, LocalDate checkInDate, LocalDate checkOutDate) {
        if (roomDTO == null) {
            return null;
        }

        AiRoomSummary summary = new AiRoomSummary();
        summary.setId(roomDTO.getId());
        summary.setRoomType(roomDTO.getRoomType());
        summary.setPropertyKind(roomDTO.getPropertyKind());
        summary.setApartmentRooms(roomDTO.getApartmentRooms());
        summary.setRoomPrice(roomDTO.getRoomPrice());
        summary.setCity(roomDTO.getCity());
        summary.setMarz(roomDTO.getMarz());
        summary.setStayTags(roomDTO.getStayTags());
        summary.setAddress(roomDTO.getAddress());
        summary.setHotelName(roomDTO.getHotelName());
        summary.setMaxAdults(roomDTO.getMaxAdults());
        summary.setMaxChildren(roomDTO.getMaxChildren());
        summary.setAvgRating(roomDTO.getAvgRating());
        summary.setReviewCount(roomDTO.getReviewCount());
        summary.setPagePath(RoomChatLinkAppender.pagePath(roomDTO.getId()));
        summary.setDistanceKm(roomDTO.getDistanceKm());
        summary.setEventProtection(roomDTO.isEventProtection() ? Boolean.TRUE : null);
        if (roomDTO.getAmenities() != null && !roomDTO.getAmenities().isEmpty()) {
            summary.setAmenities(roomDTO.getAmenities().stream().map(com.armastay.dto.AmenityDTO::getCode).toList());
        }

        if (roomDTO.getRoomDescription() != null && roomDTO.getRoomDescription().length() > 300) {
            summary.setRoomDescription(roomDTO.getRoomDescription().substring(0, 300) + "...");
        } else {
            summary.setRoomDescription(roomDTO.getRoomDescription());
        }

        long nights = StayBudgetCalculator.nights(checkInDate, checkOutDate);
        if (nights >= 1) {
            summary.setNights(nights);
            summary.setEstimatedStayTotal(
                    StayBudgetCalculator.estimatedStayTotal(roomDTO.getRoomPrice(), checkInDate, checkOutDate)
            );
        }

        return summary;
    }

    public AiToolResult mapOurException(String toolName, OurException exception) {
        return AiToolResult.failure(toolName, exception.getMessage(), "VALIDATION_ERROR");
    }
}
