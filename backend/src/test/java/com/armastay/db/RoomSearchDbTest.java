package com.armastay.db;

import com.armastay.dto.Response;
import com.armastay.dto.RoomDTO;
import com.armastay.dto.RoomSearchCriteria;
import com.armastay.entity.Booking;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;
import com.armastay.entity.User;
import com.armastay.repository.BookingRepository;
import com.armastay.service.interfaces.IReviewService;
import com.armastay.service.interfaces.IRoomService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The real Criteria API search (RoomRepositoryImpl) against MySQL, not mocks. */
// JUnit does not inherit this condition from MySqlDbTestBase, so each class repeats it.
@EnabledIfEnvironmentVariable(named = "IT_DB_URL", matches = ".+")
class RoomSearchDbTest extends MySqlDbTestBase {

    @Autowired
    private IRoomService roomService;

    @Autowired
    private IReviewService reviewService;

    @Autowired
    private BookingRepository bookingRepository;

    private Room yerevanDeluxe;
    private Room yerevanStandard;
    private Room yerevanHouse;
    private Room gyumriDeluxe;

    @BeforeEach
    void catalog() {
        // Fresh rows per test; assertions check these ids, so rows left by other tests do not matter.
        // City names are real because search validates them against the catalog.
        yerevanDeluxe = listing("Yerevan", PropertyKind.HOTEL, "Deluxe", "150", 40.1792, 44.4991);
        yerevanStandard = listing("Yerevan", PropertyKind.HOTEL, "Standard", "80", 40.1800, 44.5100);
        yerevanHouse = listing("Yerevan", PropertyKind.HOUSE, "House", "60", 40.1900, 44.5200);
        gyumriDeluxe = listing("Gyumri", PropertyKind.HOTEL, "Deluxe", "100", 40.7894, 43.8475);
    }

    @Test
    void cityAndKind() {
        Set<Long> ids = search(criteria -> {
            criteria.setCity("Ереван");
            criteria.setPropertyKind(PropertyKind.HOTEL);
        });
        assertTrue(ids.containsAll(Set.of(yerevanDeluxe.getId(), yerevanStandard.getId())));
        assertFalse(ids.contains(yerevanHouse.getId()));
        assertFalse(ids.contains(gyumriDeluxe.getId()));
    }

    @Test
    void maxPrice() {
        Set<Long> ids = search(criteria -> {
            criteria.setCity("Yerevan");
            criteria.setMaxRoomPrice(new BigDecimal("100"));
        });
        assertTrue(ids.containsAll(Set.of(yerevanStandard.getId(), yerevanHouse.getId())));
        assertFalse(ids.contains(yerevanDeluxe.getId()));
    }

    @Test
    void exactRoomTypeMatchesEveryCity() {
        Set<Long> ids = search(criteria -> criteria.setRoomType("deluxe"));
        assertTrue(ids.containsAll(Set.of(yerevanDeluxe.getId(), gyumriDeluxe.getId())));
        assertFalse(ids.contains(yerevanStandard.getId()));
    }

    @Test
    void ratingFilterUsesStoredStatsFromReviews() {
        User guest = guest("reviewer");
        Booking stay = new Booking();
        stay.setCheckInDate(LocalDate.now().minusDays(6));
        stay.setCheckOutDate(LocalDate.now().minusDays(3));
        stay.setNumOfAdults(2);
        stay.setNumOfChildren(0);
        stay.setStatus(BookingStatus.CONFIRMED);
        stay.setBookingConfirmationCode("STAY" + yerevanDeluxe.getId());
        stay.setRoom(yerevanDeluxe);
        stay.setUser(guest);
        bookingRepository.save(stay);

        assertEquals(200, reviewService.addReview(guest.getId(), yerevanDeluxe.getId(), 5, "Great").getStatusCode());

        Room stored = roomRepository.findById(yerevanDeluxe.getId()).orElseThrow();
        assertEquals(5.0, stored.getAvgRating());
        assertEquals(1, stored.getReviewCount());

        Set<Long> ids = search(criteria -> {
            criteria.setCity("Yerevan");
            criteria.setMinAvgRating(4.0);
        });
        assertEquals(Set.of(yerevanDeluxe.getId()), ids);
    }

    @Test
    void datesExcludeBookedListing() {
        User guest = guest("dates");
        Booking booked = new Booking();
        booked.setCheckInDate(LocalDate.now().plusDays(20));
        booked.setCheckOutDate(LocalDate.now().plusDays(23));
        booked.setNumOfAdults(1);
        booked.setNumOfChildren(0);
        booked.setStatus(BookingStatus.CONFIRMED);
        booked.setBookingConfirmationCode("BOOKED" + yerevanStandard.getId());
        booked.setRoom(yerevanStandard);
        booked.setUser(guest);
        bookingRepository.save(booked);

        Set<Long> overlapping = search(criteria -> {
            criteria.setCity("Yerevan");
            criteria.setCheckInDate(LocalDate.now().plusDays(21));
            criteria.setCheckOutDate(LocalDate.now().plusDays(22));
        });
        Set<Long> afterCheckout = search(criteria -> {
            criteria.setCity("Yerevan");
            criteria.setCheckInDate(LocalDate.now().plusDays(23));
            criteria.setCheckOutDate(LocalDate.now().plusDays(25));
        });
        assertFalse(overlapping.contains(yerevanStandard.getId()));
        assertTrue(afterCheckout.contains(yerevanStandard.getId()), "checkout morning is free for the next guest");
    }

    @Test
    void nearCityRanksByDistanceAndRespectsRadius() {
        Response response = roomService.searchRooms(build(criteria -> {
            criteria.setNearCity("Yerevan");
            criteria.setRadiusKm(30.0);
        }));
        assertEquals(200, response.getStatusCode(), response.getMessage());
        List<RoomDTO> rooms = response.getRoomList();
        Set<Long> ids = rooms.stream().map(RoomDTO::getId).collect(Collectors.toSet());
        assertTrue(ids.contains(yerevanDeluxe.getId()));
        assertFalse(ids.contains(gyumriDeluxe.getId()), "Gyumri is about 90 km away");
        for (int index = 1; index < rooms.size(); index++) {
            assertTrue(rooms.get(index - 1).getDistanceKm() <= rooms.get(index).getDistanceKm());
        }
    }

    @Test
    void eventProtectionFilterKeepsOnlyProtectedListings() {
        yerevanHouse.setEventProtection(true);
        roomRepository.save(yerevanHouse);

        Set<Long> ids = search(criteria -> {
            criteria.setCity("Yerevan");
            criteria.setEventProtection(true);
        });
        assertTrue(ids.contains(yerevanHouse.getId()));
        assertFalse(ids.contains(yerevanDeluxe.getId()));
        Set<Long> all = search(criteria -> criteria.setCity("Yerevan"));
        assertTrue(all.containsAll(Set.of(yerevanHouse.getId(), yerevanDeluxe.getId())), "without the filter nothing is hidden");
        assertTrue(roomService.searchRooms(build(criteria -> criteria.setCity("Yerevan"))).getRoomList().stream()
                .filter(room -> room.getId().equals(yerevanHouse.getId())).allMatch(RoomDTO::isEventProtection), "the badge flag reaches the card");
    }

    private Set<Long> search(java.util.function.Consumer<RoomSearchCriteria> filters) {
        Response response = roomService.searchRooms(build(filters));
        assertEquals(200, response.getStatusCode(), response.getMessage());
        return response.getRoomList().stream().map(RoomDTO::getId).collect(Collectors.toSet());
    }

    private static RoomSearchCriteria build(java.util.function.Consumer<RoomSearchCriteria> filters) {
        RoomSearchCriteria criteria = new RoomSearchCriteria();
        criteria.setLimit(200);
        filters.accept(criteria);
        return criteria;
    }
}
