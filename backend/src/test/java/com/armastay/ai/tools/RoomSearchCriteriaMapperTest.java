package com.armastay.ai.tools;

import com.armastay.ai.config.AiProperties;
import com.armastay.dto.RoomSearchCriteria;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RoomSearchCriteriaMapperTest {

    private RoomSearchCriteriaMapper mapper;

    @BeforeEach
    void setUp() {
        AiProperties aiProperties = new AiProperties();
        aiProperties.setDefaultMinAvgRating(4.0);

        mapper = new RoomSearchCriteriaMapper();
        org.springframework.test.util.ReflectionTestUtils.setField(mapper, "aiProperties", aiProperties);
    }

    @Test
    void fromArguments_appliesDefaultGoodRatingWhenFlagSet() {
        RoomSearchCriteria criteria = mapper.fromArguments(Map.of(
                "city", "Yerevan",
                "goodRating", true
        ));

        assertEquals(4.0, criteria.getMinAvgRating());
        assertEquals("Yerevan", criteria.getCity());
    }

    @Test
    void fromArguments_mapsNearCityAndRadius() {
        RoomSearchCriteria criteria = mapper.fromArguments(Map.of(
                "nearCity", "Севан",
                "radiusKm", 40,
                "goodRating", true
        ));

        assertEquals("Севан", criteria.getNearCity());
        assertEquals(40.0, criteria.getRadiusKm());
        assertEquals(4.0, criteria.getMinAvgRating());
    }

    @Test
    void fromArguments_mapsSeveralCities() {
        RoomSearchCriteria criteria = mapper.fromArguments(Map.of(
                "cityIn", java.util.List.of("Yerevan", "Gyumri"),
                "minAvgRating", 4
        ));

        assertEquals(java.util.List.of("Yerevan", "Gyumri"), criteria.getCityIn());
        assertEquals(4.0, criteria.getMinAvgRating());
        assertEquals(com.armastay.dto.RoomSearchSortBy.AVG_RATING, criteria.getSortBy());
        assertEquals(org.springframework.data.domain.Sort.Direction.DESC, criteria.getSortDirection());
    }

    @Test
    void fromArguments_mapsConversationPageForMoreResults() {
        RoomSearchCriteria criteria = mapper.fromArguments(Map.of(
                "city", "Yerevan",
                "minAvgRating", 3,
                "ratingOperator", "GT",
                "minRoomPrice", 10,
                "minPriceOperator", "GT",
                "page", 1
        ));

        assertEquals(1, criteria.getPage());
        assertEquals(com.armastay.dto.RatingOperator.GT, criteria.getRatingOperator());
        assertEquals(com.armastay.dto.RoomPriceOperator.GT, criteria.getMinRoomPriceOperator());
    }

    @Test
    void fromArguments_explicitMinAvgRatingWinsOverGoodRatingFlag() {
        RoomSearchCriteria criteria = mapper.fromArguments(Map.of(
                "goodRating", true,
                "minAvgRating", 4.5
        ));

        assertEquals(4.5, criteria.getMinAvgRating());
    }

    @Test
    void fromArguments_defaultsRatingFloorToInclusiveGte() {
        RoomSearchCriteria criteria = mapper.fromArguments(Map.of("minAvgRating", 4.5));

        assertEquals(4.5, criteria.getMinAvgRating());
        assertEquals(com.armastay.dto.RatingOperator.GTE, criteria.getRatingOperator());
    }

    @Test
    void fromArguments_mapsOctoberAvailabilityScenarioWithGoodRating() {
        RoomSearchCriteria criteria = mapper.fromArguments(Map.of(
                "city", "Yerevan",
                "roomType", "Deluxe",
                "goodRating", true,
                "checkInDate", "2026-10-10",
                "checkOutDate", "2026-10-15"
        ));

        assertEquals("Yerevan", criteria.getCity());
        assertEquals("Deluxe", criteria.getRoomType());
        assertEquals(4.0, criteria.getMinAvgRating());
        assertEquals(java.time.LocalDate.of(2026, 10, 10), criteria.getCheckInDate());
        assertEquals(java.time.LocalDate.of(2026, 10, 15), criteria.getCheckOutDate());
    }

    @Test
    void fromArguments_doesNotApplyDefaultWhenGoodRatingFalse() {
        RoomSearchCriteria criteria = mapper.fromArguments(Map.of(
                "city", "Sevan",
                "goodRating", false
        ));

        assertNull(criteria.getMinAvgRating());
    }

    @Test
    void fromArguments_rejectsInvalidPrice() {
        AiToolValidationException exception = assertThrows(AiToolValidationException.class,
                () -> mapper.fromArguments(Map.of("maxRoomPrice", "cheap")));

        assertTrue(exception.getMessage().contains("maxRoomPrice"));
    }

    @Test
    void readRoomId_rejectsInvalidValue() {
        AiToolValidationException exception = assertThrows(AiToolValidationException.class,
                () -> mapper.readRoomId(Map.of("roomId", 0)));

        assertTrue(exception.getMessage().contains("roomId"));
    }

    @Test
    void fromArguments_convertsTotalBudgetToNightlyCapWhenDatesPresent() {
        RoomSearchCriteria criteria = mapper.fromArguments(Map.of(
                "city", "Yerevan",
                "totalBudget", 700,
                "checkInDate", "2026-10-10",
                "checkOutDate", "2026-10-15",
                "minMaxAdults", 2,
                "goodRating", true
        ));

        assertEquals(0, new java.math.BigDecimal("700").compareTo(criteria.getTotalBudget()));
        assertEquals(0, new java.math.BigDecimal("140.00").compareTo(criteria.getMaxRoomPrice()));
        assertEquals(2, criteria.getMinMaxAdults());
        assertEquals(4.0, criteria.getMinAvgRating());
    }

    @Test
    void toSummary_includesStayTotalWhenDatesProvided() {
        com.armastay.dto.RoomDTO roomDTO = new com.armastay.dto.RoomDTO();
        roomDTO.setId(42L);
        roomDTO.setCity("Yerevan");
        roomDTO.setRoomType("Deluxe");
        roomDTO.setRoomPrice(new java.math.BigDecimal("140.00"));

        AiRoomSummary summary = mapper.toSummary(
                roomDTO,
                java.time.LocalDate.of(2026, 10, 10),
                java.time.LocalDate.of(2026, 10, 15));

        assertEquals(5L, summary.getNights());
        assertEquals(new java.math.BigDecimal("700.00"), summary.getEstimatedStayTotal());
        assertEquals("/room-details-book/42", summary.getPagePath());
    }

    @Test
    void fromArguments_mapsApartmentRooms() {
        RoomSearchCriteria criteria = mapper.fromArguments(Map.of(
                "city", "Sevan",
                "apartmentRooms", 1
        ));

        assertEquals("Sevan", criteria.getCity());
        assertEquals(1, criteria.getApartmentRooms());
        assertNull(criteria.getRoomType());
        assertNull(criteria.getPropertyKind());
    }

    @Test
    void fromArguments_mapsHouseNearSevan() {
        RoomSearchCriteria criteria = mapper.fromArguments(Map.of(
                "nearCity", "Sevan",
                "propertyKind", "HOUSE"
        ));

        assertEquals("Sevan", criteria.getNearCity());
        assertEquals(com.armastay.entity.PropertyKind.HOUSE, criteria.getPropertyKind());
        assertNull(criteria.getRoomType());
        assertNull(criteria.getCity());
    }

    @Test
    void fromArguments_mapsRussianDomAliasToHouseNotRoomType() {
        RoomSearchCriteria criteria = mapper.fromArguments(Map.of(
                "nearCity", "Севан",
                "propertyKind", "дом"
        ));

        assertEquals(com.armastay.entity.PropertyKind.HOUSE, criteria.getPropertyKind());
        assertNull(criteria.getRoomType());
    }

    @Test
    void fromArguments_rejectsUnknownPropertyKind() {
        AiToolValidationException exception = assertThrows(AiToolValidationException.class,
                () -> mapper.fromArguments(Map.of("propertyKind", "villa")));

        assertTrue(exception.getMessage().contains("propertyKind"));
    }

    @Test
    void toSummary_copiesPropertyKind() {
        com.armastay.dto.RoomDTO roomDTO = new com.armastay.dto.RoomDTO();
        roomDTO.setId(9L);
        roomDTO.setCity("Sevan");
        roomDTO.setPropertyKind(com.armastay.entity.PropertyKind.HOUSE);

        AiRoomSummary summary = mapper.toSummary(roomDTO);

        assertEquals(com.armastay.entity.PropertyKind.HOUSE, summary.getPropertyKind());
        assertEquals("/room-details-book/9", summary.getPagePath());
    }

    @Test
    void fromArguments_mapsLakeHouseAndSkiHotel() {
        RoomSearchCriteria lakeHouse = mapper.fromArguments(Map.of(
                "stayTag", "озеро",
                "propertyKind", "HOUSE"
        ));
        assertEquals(com.armastay.entity.StayTag.LAKE, lakeHouse.getStayTag());
        assertEquals(com.armastay.entity.PropertyKind.HOUSE, lakeHouse.getPropertyKind());

        RoomSearchCriteria skiHotel = mapper.fromArguments(Map.of(
                "city", "Tsaghkadzor",
                "stayTag", "SKI",
                "propertyKind", "HOTEL"
        ));
        assertEquals(com.armastay.entity.StayTag.SKI, skiHotel.getStayTag());
        assertEquals("Tsaghkadzor", skiHotel.getCity());
    }
}
