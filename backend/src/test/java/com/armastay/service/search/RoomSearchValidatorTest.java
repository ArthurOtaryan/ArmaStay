package com.armastay.service.search;

import com.armastay.dto.RoomSearchCriteria;
import com.armastay.dto.RoomSearchSortBy;
import com.armastay.exception.OurException;
import com.armastay.repository.RoomRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.Sort;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RoomSearchValidatorTest {

    @Mock
    private RoomRepository roomRepository;

    @InjectMocks
    private RoomSearchValidator roomSearchValidator;

    @BeforeEach
    void setUp() {
        when(roomRepository.findDistinctCities()).thenReturn(Arrays.asList(
                "Yerevan", "Sevan", "Dilijan", "Gyumri", "Vanadzor"));
        when(roomRepository.findDistinctRoomTypes()).thenReturn(Arrays.asList("Standard", "Deluxe", "Suite"));
        org.springframework.test.util.ReflectionTestUtils.setField(
                roomSearchValidator, "cityAliasResolver", new com.armastay.ai.support.CityAliasResolver());
        org.springframework.test.util.ReflectionTestUtils.setField(
                roomSearchValidator, "cityGeoCatalog", new com.armastay.ai.support.CityGeoCatalog());
    }

    @Test
    void validateAndNormalize_acceptsValidCriteria() {
        RoomSearchCriteria criteria = new RoomSearchCriteria();
        criteria.setCity("yerevan");
        criteria.setRoomType("Standard");
        criteria.setMaxRoomPrice(new BigDecimal("200"));
        criteria.setMinAvgRating(4.0);
        criteria.setMinMaxAdults(2);
        criteria.setSortBy(RoomSearchSortBy.ROOM_PRICE);
        criteria.setSortDirection(Sort.Direction.ASC);
        criteria.setLimit(25);

        RoomSearchCriteria validated = roomSearchValidator.validateAndNormalize(criteria);

        assertEquals("Yerevan", validated.getCity());
        assertEquals(25, validated.getLimit());
        assertEquals(RoomSearchSortBy.ROOM_PRICE, validated.getSortBy());
    }

    @Test
    void validateAndNormalize_rejectsRatingOutsideFivePointScale() {
        RoomSearchCriteria criteria = new RoomSearchCriteria();
        criteria.setMinAvgRating(5.5);

        OurException exception = assertThrows(
                OurException.class,
                () -> roomSearchValidator.validateAndNormalize(criteria));

        assertTrue(exception.getMessage().contains("minAvgRating"));
    }

    @Test
    void validateAndNormalize_keepsSeveralCities() {
        RoomSearchCriteria criteria = new RoomSearchCriteria();
        criteria.setCityIn(List.of("Ереван", "Гюмри"));

        RoomSearchCriteria validated = roomSearchValidator.validateAndNormalize(criteria);

        assertNull(validated.getCity());
        assertEquals(List.of("Yerevan", "Gyumri"), validated.getCityIn());
    }

    @Test
    void validateAndNormalize_rejectsInvalidCity() {
        RoomSearchCriteria criteria = new RoomSearchCriteria();
        criteria.setCity("Sevastopol");

        OurException exception = assertThrows(OurException.class,
                () -> roomSearchValidator.validateAndNormalize(criteria));

        assertTrue(exception.getMessage().contains("Invalid city"));
    }

    @Test
    void validateAndNormalize_acceptsRussianCityAlias() {
        RoomSearchCriteria criteria = new RoomSearchCriteria();
        criteria.setCity("Ереван");

        RoomSearchCriteria validated = roomSearchValidator.validateAndNormalize(criteria);

        assertEquals("Yerevan", validated.getCity());
    }

    @Test
    void validateAndNormalize_acceptsArmenianCityAlias() {
        RoomSearchCriteria criteria = new RoomSearchCriteria();
        criteria.setCity("Երևան");

        RoomSearchCriteria validated = roomSearchValidator.validateAndNormalize(criteria);

        assertEquals("Yerevan", validated.getCity());
    }

    @Test
    void validateAndNormalize_nearCitySetsCoordinatesAndClearsExactCity() {
        RoomSearchCriteria criteria = new RoomSearchCriteria();
        criteria.setNearCity("Севан");
        criteria.setCity("Yerevan");

        RoomSearchCriteria validated = roomSearchValidator.validateAndNormalize(criteria);

        assertEquals("Sevan", validated.getNearCity());
        assertNull(validated.getCity());
        assertEquals(50.0, validated.getRadiusKm());
        assertNotNull(validated.getNearLatitude());
        assertNotNull(validated.getNearLongitude());
        assertEquals(RoomSearchSortBy.DISTANCE, validated.getSortBy());
        assertEquals(Sort.Direction.ASC, validated.getSortDirection());
    }

    @Test
    void validateAndNormalize_rejectsInvalidRoomType() {
        RoomSearchCriteria criteria = new RoomSearchCriteria();
        criteria.setRoomType("Apartment");

        OurException exception = assertThrows(OurException.class,
                () -> roomSearchValidator.validateAndNormalize(criteria));

        assertTrue(exception.getMessage().contains("Invalid roomType"));
    }

    @Test
    void validateAndNormalize_rejectsInvalidApartmentRooms() {
        RoomSearchCriteria criteria = new RoomSearchCriteria();
        criteria.setApartmentRooms(5);

        OurException exception = assertThrows(OurException.class,
                () -> roomSearchValidator.validateAndNormalize(criteria));

        assertTrue(exception.getMessage().contains("apartmentRooms"));
    }

    @Test
    void validateAndNormalize_acceptsApartmentRooms() {
        RoomSearchCriteria criteria = new RoomSearchCriteria();
        criteria.setApartmentRooms(1);

        RoomSearchCriteria validated = roomSearchValidator.validateAndNormalize(criteria);

        assertEquals(1, validated.getApartmentRooms());
    }

    @Test
    void validateAndNormalize_requiresBothDatesForAvailability() {
        RoomSearchCriteria criteria = new RoomSearchCriteria();
        criteria.setCheckInDate(LocalDate.now());

        OurException exception = assertThrows(OurException.class,
                () -> roomSearchValidator.validateAndNormalize(criteria));

        assertTrue(exception.getMessage().contains("Both checkInDate and checkOutDate"));
    }

    @Test
    void validateAndNormalize_capsLimitToMax() {
        RoomSearchCriteria criteria = new RoomSearchCriteria();
        criteria.setLimit(500);

        RoomSearchCriteria validated = roomSearchValidator.validateAndNormalize(criteria);

        assertEquals(RoomSearchValidator.MAX_LIMIT, validated.getLimit());
    }

    @Test
    void validateAndNormalize_keepsNullPropertyKindAsBoth() {
        RoomSearchCriteria criteria = new RoomSearchCriteria();

        RoomSearchCriteria validated = roomSearchValidator.validateAndNormalize(criteria);

        assertNull(validated.getPropertyKind());
    }

    @Test
    void validateAndNormalize_keepsHousePropertyKind() {
        RoomSearchCriteria criteria = new RoomSearchCriteria();
        criteria.setPropertyKind(com.armastay.entity.PropertyKind.HOUSE);

        RoomSearchCriteria validated = roomSearchValidator.validateAndNormalize(criteria);

        assertEquals(com.armastay.entity.PropertyKind.HOUSE, validated.getPropertyKind());
    }

    @Test
    void lakeTagResolvesToSevanCities() {
        RoomSearchCriteria criteria = new RoomSearchCriteria();
        criteria.setStayTag(com.armastay.entity.StayTag.LAKE);
        criteria.setPropertyKind(com.armastay.entity.PropertyKind.HOUSE);

        RoomSearchCriteria validated = roomSearchValidator.validateAndNormalize(criteria);

        assertEquals(List.of("Sevan"), validated.getCityIn());
        assertEquals("Sevan", validated.getCityIn().get(0));
    }

    @Test
    void kotaykMarzAliasResolvesWhenCitiesExist() {
        when(roomRepository.findDistinctCities()).thenReturn(List.of(
                "Yerevan", "Sevan", "Tsaghkadzor", "Hrazdan", "Abovyan"));
        RoomSearchCriteria criteria = new RoomSearchCriteria();
        criteria.setMarz("Котайк");

        RoomSearchCriteria validated = roomSearchValidator.validateAndNormalize(criteria);

        assertEquals("Kotayk", validated.getMarz());
        assertTrue(validated.getCityIn().contains("Tsaghkadzor"));
        assertTrue(validated.getCityIn().contains("Hrazdan"));
    }

    @Test
    void validateAndNormalize_exactRoomTypeUsesStoredSpelling() {
        RoomSearchCriteria criteria = new RoomSearchCriteria();
        criteria.setRoomType("deluxe");

        RoomSearchCriteria validated = roomSearchValidator.validateAndNormalize(criteria);

        assertEquals("Deluxe", validated.getRoomType());
        org.junit.jupiter.api.Assertions.assertTrue(validated.isRoomTypeExact());
    }

    @Test
    void validateAndNormalize_partialRoomTypeStaysPartial() {
        RoomSearchCriteria criteria = new RoomSearchCriteria();
        criteria.setRoomType("lux");

        RoomSearchCriteria validated = roomSearchValidator.validateAndNormalize(criteria);

        assertEquals("lux", validated.getRoomType());
        org.junit.jupiter.api.Assertions.assertFalse(validated.isRoomTypeExact());
    }

    @Test
    void validateAndNormalize_nearVillageFromGeoNamesUsesItsCoordinates() {
        RoomSearchCriteria criteria = new RoomSearchCriteria();
        criteria.setNearCity("Мармашен");

        RoomSearchCriteria validated = roomSearchValidator.validateAndNormalize(criteria);

        assertEquals("Marmashen", validated.getNearCity());
        assertEquals(50.0, validated.getRadiusKm());
        assertEquals(40.83, validated.getNearLatitude(), 0.05);
        assertEquals(43.78, validated.getNearLongitude(), 0.05);
    }

    @Test
    void validateAndNormalize_yerevanDistrictSearchesAroundIt() {
        RoomSearchCriteria criteria = new RoomSearchCriteria();
        criteria.setCity("Шенгавит");

        RoomSearchCriteria validated = roomSearchValidator.validateAndNormalize(criteria);

        assertNull(validated.getCity(), "listings there are stored under Yerevan");
        assertEquals("Shengavit", validated.getNearCity());
        assertEquals(40.156, validated.getNearLatitude(), 0.01);
        assertEquals(RoomSearchSortBy.DISTANCE, validated.getSortBy());
    }

    @Test
    void validateAndNormalize_cityWithListingsStaysAnExactFilter() {
        RoomSearchCriteria criteria = new RoomSearchCriteria();
        criteria.setCity("Gyumri");

        RoomSearchCriteria validated = roomSearchValidator.validateAndNormalize(criteria);

        assertEquals("Gyumri", validated.getCity());
        assertNull(validated.getNearCity());
    }

    @Test
    void validateAndNormalize_nearEventUsesTheVenueTheEventDaysAndDistanceOrder() {
        com.armastay.events.EventFinder finder = org.mockito.Mockito.mock(com.armastay.events.EventFinder.class);
        com.armastay.entity.Event event = new com.armastay.entity.Event();
        event.setId(7L);
        event.setTitle("Arena Show");
        event.setLatitude(40.1881503);
        event.setLongitude(44.4833297);
        event.setStartsOn(LocalDate.now().plusDays(10));
        event.setEndsOn(LocalDate.now().plusDays(11));
        when(finder.approvedUpcoming(7L)).thenReturn(java.util.Optional.of(event));
        when(finder.approvedUpcoming(8L)).thenReturn(java.util.Optional.empty());
        org.springframework.test.util.ReflectionTestUtils.setField(roomSearchValidator, "eventFinder", finder);
        org.springframework.test.util.ReflectionTestUtils.setField(roomSearchValidator, "eventRadiusKm", 15.0);
        RoomSearchCriteria criteria = new RoomSearchCriteria();
        criteria.setNearEventId(7L);
        criteria.setCity("Gyumri");

        RoomSearchCriteria validated = roomSearchValidator.validateAndNormalize(criteria);

        assertNull(validated.getCity(), "the venue replaces any city filter");
        assertEquals(40.1881503, validated.getNearLatitude());
        assertEquals(15.0, validated.getRadiusKm());
        assertEquals(LocalDate.now().plusDays(10), validated.getCheckInDate());
        assertEquals(LocalDate.now().plusDays(12), validated.getCheckOutDate());
        assertEquals(RoomSearchSortBy.DISTANCE, validated.getSortBy());

        RoomSearchCriteria unknown = new RoomSearchCriteria();
        unknown.setNearEventId(8L);
        assertThrows(OurException.class, () -> roomSearchValidator.validateAndNormalize(unknown));
    }
}
