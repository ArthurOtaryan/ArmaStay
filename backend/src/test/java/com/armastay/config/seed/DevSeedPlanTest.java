package com.armastay.config.seed;

import com.armastay.ai.support.CityAliasResolver;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.RoomModerationStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DevSeedPlanTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 9, 2);

    private final List<DevSeedPlan.RoomSpec> rooms = DevSeedPlan.rooms();

    @Test
    void catalogHasFiftyHotelsAndFiftyHousesInRealTowns() {
        assertEquals(DevSeedPlan.LISTING_COUNT, rooms.size());
        assertEquals(DevSeedPlan.HOTEL_ROOM_COUNT, rooms.stream().filter(room -> room.propertyKind() == PropertyKind.HOTEL).count());
        assertEquals(DevSeedPlan.HOUSE_COUNT, rooms.stream().filter(room -> room.propertyKind() == PropertyKind.HOUSE).count());

        CityAliasResolver aliases = new CityAliasResolver();
        Set<String> cities = rooms.stream().map(DevSeedPlan.RoomSpec::city).collect(Collectors.toSet());
        assertEquals(16, cities.size());
        cities.forEach(city -> assertEquals(city, aliases.resolve(city), "city must use the canonical English name"));
        assertTrue(cities.containsAll(Set.of("Yerevan", "Gyumri", "Dilijan", "Sevan", "Tsaghkadzor", "Jermuk")));

        assertEquals(Set.of("Standard", "Deluxe", "House"),
                rooms.stream().map(DevSeedPlan.RoomSpec::roomType).collect(Collectors.toSet()));
        assertTrue(rooms.stream().allMatch(room -> room.apartmentRooms() >= 1 && room.apartmentRooms() <= 4));
        assertEquals(Set.of(1, 2, 3, 4), rooms.stream()
                .filter(room -> room.propertyKind() == PropertyKind.HOUSE)
                .map(DevSeedPlan.RoomSpec::apartmentRooms).collect(Collectors.toSet()));
        assertTrue(rooms.stream().allMatch(room -> room.price().signum() > 0 && room.maxAdults() >= 1));
    }

    @Test
    void hotelsListStandardOrDeluxeRooms() {
        Map<String, Set<String>> typesByHotel = rooms.stream()
                .filter(room -> room.propertyKind() == PropertyKind.HOTEL)
                .collect(Collectors.groupingBy(room -> room.hotelName() + "@" + room.city(),
                        Collectors.mapping(DevSeedPlan.RoomSpec::roomType, Collectors.toSet())));
        assertEquals(DevSeedPlan.HOTEL_COUNT, typesByHotel.size());
        typesByHotel.forEach((hotel, types) -> assertTrue(Set.of("Standard", "Deluxe").containsAll(types), hotel));
        assertEquals(15, typesByHotel.values().stream().filter(types -> types.size() == 2).count(), "hotels with two room types");
        assertTrue(DevSeedPlan.firstYerevanDeluxeUnder200() >= 0);
    }

    @Test
    void everyListingHasThreeToFiveCreditedCommonsPhotos() {
        for (DevSeedPlan.RoomSpec room : rooms) {
            int count = room.photos().size();
            assertTrue(count >= DevSeedPlan.MIN_PHOTOS_PER_LISTING && count <= DevSeedPlan.MAX_PHOTOS_PER_LISTING, room.hotelName());
            Set<String> own = new HashSet<>();
            for (DevSeedPlan.PhotoSpec photo : room.photos()) {
                assertTrue(own.add(photo.url()), "photo twice in one listing: " + photo.url());
                assertTrue(photo.url().startsWith("https://commons.wikimedia.org/") || photo.url().startsWith("https://upload.wikimedia.org/"),
                        photo.url());
                assertTrue(photo.url().length() <= 512, "room_images.url is VARCHAR(512)");
                assertTrue(photo.source().startsWith("https://commons.wikimedia.org/"), photo.source());
                assertFalse(photo.author().isBlank());
                assertFalse(photo.license().isBlank());
            }
        }
    }

    @Test
    void realHotelsGetNoInventedReviewsAndSayItIsADemo() {
        for (DevSeedPlan.RoomSpec room : rooms) {
            if (room.propertyKind() == PropertyKind.HOTEL) {
                assertTrue(room.reviewScores().isEmpty(), "invented review on a real hotel: " + room.hotelName());
                assertTrue(room.description().contains("не сотрудничает с ArmaStay"), room.hotelName());
            }
        }
    }

    @Test
    void demoHostOwnsAnApprovedSevanHouseAndAPendingDilijanHouse() {
        List<DevSeedPlan.RoomSpec> hostHouses = rooms.stream()
                .filter(room -> DevSeedPlan.HOST_EMAIL.equals(room.ownerEmail())).toList();
        assertEquals(DevSeedPlan.HOST_LISTING_COUNT, hostHouses.size());
        DevSeedPlan.RoomSpec approved = rooms.get(DevSeedPlan.hostApprovedRoomIndex());
        assertEquals("Sevan Lakeside House", approved.hotelName());
        assertEquals(RoomModerationStatus.APPROVED, approved.moderationStatus());
        assertTrue(hostHouses.stream().anyMatch(room -> "Dilijan Forest House".equals(room.hotelName())
                && room.moderationStatus() == RoomModerationStatus.PENDING));
    }

    @Test
    void usersMatchTheReadme() {
        List<DevSeedPlan.UserSpec> users = DevSeedPlan.users();
        assertEquals(DevSeedPlan.USER_COUNT, users.size());
        assertEquals(2, users.stream().filter(user -> "ADMIN".equals(user.role())).count());
        assertEquals(1, users.stream().filter(user -> "LANDLORD".equals(user.role())).count());
        assertEquals(DevSeedPlan.MARKER_EMAIL, users.get(DevSeedPlan.guestUserIndex()).email());
    }

    @Test
    void confirmedStaysNeverOverlapAndFitTheListing() {
        List<DevSeedPlan.BookingSpec> bookings = DevSeedPlan.bookings(TODAY);
        Map<Integer, List<DevSeedPlan.BookingSpec>> byRoom = bookings.stream()
                .filter(booking -> booking.status() == BookingStatus.CONFIRMED)
                .collect(Collectors.groupingBy(DevSeedPlan.BookingSpec::roomIndex));
        byRoom.forEach((room, stays) -> {
            for (int a = 0; a < stays.size(); a++) {
                for (int b = a + 1; b < stays.size(); b++) {
                    DevSeedPlan.BookingSpec first = stays.get(a);
                    DevSeedPlan.BookingSpec second = stays.get(b);
                    assertFalse(first.checkIn().isBefore(second.checkOut()) && second.checkIn().isBefore(first.checkOut()),
                            "overlapping stays on listing " + room);
                }
            }
        });
        for (DevSeedPlan.BookingSpec booking : bookings) {
            DevSeedPlan.RoomSpec room = rooms.get(booking.roomIndex());
            assertTrue(booking.checkOut().isAfter(booking.checkIn()));
            assertTrue(booking.numOfAdults() >= 1 && booking.numOfAdults() <= room.maxAdults());
            assertTrue(booking.numOfChildren() <= room.maxChildren());
        }
        assertEquals(bookings.size(), bookings.stream().map(DevSeedPlan.BookingSpec::confirmationCode).distinct().count());

        int yerevanDeluxe = DevSeedPlan.firstYerevanDeluxeUnder200();
        assertTrue(bookings.stream().anyMatch(booking -> booking.roomIndex() == yerevanDeluxe
                && booking.checkIn().equals(LocalDate.of(2026, 10, 10))
                && booking.checkOut().equals(LocalDate.of(2026, 10, 15))));
        assertTrue(bookings.stream().anyMatch(booking -> "SEED-HOST-INCOMING".equals(booking.confirmationCode())
                && booking.roomIndex() == DevSeedPlan.hostApprovedRoomIndex()));
        assertTrue(bookings.stream().anyMatch(booking -> booking.status() == BookingStatus.CANCELLED));
        assertTrue(bookings.stream().anyMatch(booking -> booking.checkIn().isAfter(TODAY)));
    }

    @Test
    void everyReviewFollowsAFinishedStayByTheSameGuest() {
        List<DevSeedPlan.BookingSpec> bookings = DevSeedPlan.bookings(TODAY);
        List<DevSeedPlan.ReviewSpec> reviews = DevSeedPlan.reviews(TODAY);
        Set<String> pairs = new HashSet<>();
        for (DevSeedPlan.ReviewSpec review : reviews) {
            assertTrue(review.rating() >= 1 && review.rating() <= 5);
            assertFalse(review.comment().isBlank());
            assertTrue(pairs.add(review.userIndex() + ":" + review.roomIndex()), "one review per guest per listing");
            assertTrue(bookings.stream().anyMatch(booking -> booking.roomIndex() == review.roomIndex()
                    && booking.userIndex() == review.userIndex()
                    && booking.status() == BookingStatus.CONFIRMED
                    && !booking.checkOut().isAfter(TODAY)), "review without a finished stay");
        }

        Map<Integer, Double> averages = reviews.stream().collect(Collectors.groupingBy(
                DevSeedPlan.ReviewSpec::roomIndex, Collectors.averagingInt(DevSeedPlan.ReviewSpec::rating)));
        assertTrue(averages.size() > 30 && averages.size() < DevSeedPlan.HOUSE_COUNT, "most houses, not all, are reviewed");
        assertTrue(averages.keySet().stream().allMatch(index -> rooms.get(index).propertyKind() == PropertyKind.HOUSE),
                "real hotels have no invented reviews");
        assertTrue(averages.values().stream().anyMatch(avg -> avg < 3.0), "some weak listings");
        assertTrue(averages.values().stream().anyMatch(avg -> avg >= 4.6), "some excellent listings");
        assertTrue(rooms.stream().map(DevSeedPlan.RoomSpec::price).distinct().count() > 50);
        assertTrue(rooms.stream().anyMatch(room -> room.price().compareTo(new BigDecimal("150")) > 0));
    }
}
