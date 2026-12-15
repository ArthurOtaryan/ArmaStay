package com.armastay.utils;

import com.armastay.dto.*;
import com.armastay.entity.*;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class UtilsTest {

    @Test
    void generateRandomConfirmationCode_ValidLength_ReturnsCorrectLength() {
        // Arrange
        int length = 10;

        // Act
        String code = Utils.generateRandomConfirmationCode(length);

        // Assert
        assertEquals(length, code.length());
        assertTrue(code.matches("^[A-Z0-9]+$")); // Only uppercase letters and numbers
    }

    @Test
    void mapUserEntityToUserDTO_ValidUser_ReturnsCorrectDTO() {
        // Arrange
        User user = new User();
        user.setId(1L);
        user.setFirstName("John");
        user.setLastName("Doe");
        user.setEmail("john@example.com");
        user.setCountryCode("+1");
        user.setPhoneNumber("1234567890");
        user.setFullPhoneNumber("+11234567890");
        user.setRole("USER");

        // Act
        UserDTO userDTO = Utils.mapUserEntityToUserDTO(user);

        // Assert
        assertEquals(user.getId(), userDTO.getId());
        assertEquals(user.getFirstName(), userDTO.getFirstName());
        assertEquals(user.getLastName(), userDTO.getLastName());
        assertEquals(user.getEmail(), userDTO.getEmail());
        assertEquals(user.getCountryCode(), userDTO.getCountryCode());
        assertEquals(user.getPhoneNumber(), userDTO.getPhoneNumber());
        assertEquals(user.getFullPhoneNumber(), userDTO.getFullPhoneNumber());
        assertEquals(user.getRole(), userDTO.getRole());
        assertNull(userDTO.getProfilePhotoUrl());
        user.setProfilePhotoUrl("https://cdn.example/avatar.jpg");
        assertEquals("https://cdn.example/avatar.jpg", Utils.mapUserEntityToUserDTO(user).getProfilePhotoUrl());
    }

    @Test
    void mapRoomEntityToRoomDTO_ValidRoom_ReturnsCorrectDTO() {
        // Arrange
        Room room = new Room();
        room.setId(1L);
        room.setRoomType("Deluxe");
        room.setRoomPrice(new BigDecimal("150.00"));
        room.setRoomPhotoUrl("http://example.com/photo.jpg");
        room.setRoomDescription("Luxurious room with ocean view");
        room.setAddress("123 Beach St");
        room.setCity("Miami");
        room.setLatitude(25.7617);
        room.setLongitude(-80.1918);
        room.setMaxAdults(2);
        room.setMaxChildren(2);
        room.setHotelName("Ocean View Hotel");

        // Act
        RoomDTO roomDTO = Utils.mapRoomEntityToRoomDTO(room);

        // Assert
        assertEquals(room.getId(), roomDTO.getId());
        assertEquals(room.getRoomType(), roomDTO.getRoomType());
        assertEquals(room.getRoomPrice(), roomDTO.getRoomPrice());
        assertEquals(room.getRoomPhotoUrl(), roomDTO.getRoomPhotoUrl());
        assertEquals(room.getRoomDescription(), roomDTO.getRoomDescription());
        assertEquals(room.getAddress(), roomDTO.getAddress());
        assertEquals(room.getCity(), roomDTO.getCity());
        assertEquals(room.getLatitude(), roomDTO.getLatitude());
        assertEquals(room.getLongitude(), roomDTO.getLongitude());
        assertEquals(room.getMaxAdults(), roomDTO.getMaxAdults());
        assertEquals(room.getMaxChildren(), roomDTO.getMaxChildren());
        assertEquals(room.getApartmentRooms(), roomDTO.getApartmentRooms());
        assertEquals(room.getHotelName(), roomDTO.getHotelName());
        assertEquals(com.armastay.entity.PropertyKind.HOTEL, roomDTO.getPropertyKind());
        assertEquals(RoomModerationStatus.APPROVED, roomDTO.getModerationStatus());
        assertNotNull(roomDTO.getImages());
        assertTrue(roomDTO.getImages().isEmpty());
    }

    @Test
    void mapRoomEntityToRoomDTO_WithGallery_IncludesImages() {
        Room room = new Room();
        room.setId(1L);
        room.setHotelName("Ocean View Hotel");
        room.setPrimaryPhoto("http://example.com/photo.jpg", "cid-1");

        RoomDTO roomDTO = Utils.mapRoomEntityToRoomDTO(room);

        assertEquals("http://example.com/photo.jpg", roomDTO.getRoomPhotoUrl());
        assertEquals(1, roomDTO.getImages().size());
        assertEquals("http://example.com/photo.jpg", roomDTO.getImages().get(0).getUrl());
        assertTrue(roomDTO.getImages().get(0).isPrimary());
        assertEquals(0, roomDTO.getImages().get(0).getDisplayOrder());
    }

    @Test
    void mapRoomEntityToRoomDTO_WithOwner_IncludesOwner() {
        User owner = new User();
        owner.setId(5L);
        owner.setEmail("host@example.com");
        owner.setFirstName("Host");
        owner.setLastName("Owner");

        Room room = new Room();
        room.setId(1L);
        room.setOwner(owner);

        RoomDTO publicDTO = Utils.mapRoomEntityToRoomDTO(room);
        RoomDTO adminDTO = Utils.mapRoomEntityToAdminRoomDTO(room);

        assertEquals(5L, publicDTO.getOwnerId());
        assertEquals("Host", publicDTO.getOwnerFirstName());
        assertEquals("Owner", publicDTO.getOwnerLastName());
        assertNull(publicDTO.getOwnerEmail(), "public cards must not expose the host's e-mail");
        assertEquals("host@example.com", adminDTO.getOwnerEmail());
    }

    @Test
    void mapBookingEntityToBookingDTO_ValidBooking_ReturnsCorrectDTO() {
        // Arrange
        Booking booking = new Booking();
        booking.setId(1L);
        booking.setCheckInDate(LocalDate.now());
        booking.setCheckOutDate(LocalDate.now().plusDays(3));
        booking.setNumOfAdults(2);
        booking.setNumOfChildren(1);
        booking.setTotalNumOfGuest(3);
        booking.setBookingConfirmationCode("ABC123");
        booking.setTotalPrice(new BigDecimal("450.00"));

        // Act
        BookingDTO bookingDTO = Utils.mapBookingEntityToBookingDTO(booking);

        // Assert
        assertEquals(booking.getId(), bookingDTO.getId());
        assertEquals(booking.getCheckInDate(), bookingDTO.getCheckInDate());
        assertEquals(booking.getCheckOutDate(), bookingDTO.getCheckOutDate());
        assertEquals(booking.getNumOfAdults(), bookingDTO.getNumOfAdults());
        assertEquals(booking.getNumOfChildren(), bookingDTO.getNumOfChildren());
        assertEquals(booking.getTotalNumOfGuest(), bookingDTO.getTotalNumOfGuest());
        assertEquals(booking.getBookingConfirmationCode(), bookingDTO.getBookingConfirmationCode());
        assertEquals(booking.getTotalPrice(), bookingDTO.getTotalPrice());
    }

    @Test
    void mapBookingEntityToPublicOccupancyDTO_OmitsCodesAndGuest() {
        User guest = new User();
        guest.setId(3L);
        guest.setEmail("guest@example.com");
        Booking booking = new Booking();
        booking.setId(9L);
        booking.setBookingConfirmationCode("LEAK-ME");
        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setCheckInDate(LocalDate.of(2026, 11, 1));
        booking.setCheckOutDate(LocalDate.of(2026, 11, 4));
        booking.setUser(guest);

        BookingDTO dto = Utils.mapBookingEntityToPublicOccupancyDTO(booking);

        assertEquals(LocalDate.of(2026, 11, 1), dto.getCheckInDate());
        assertEquals(LocalDate.of(2026, 11, 4), dto.getCheckOutDate());
        assertEquals(BookingStatus.CONFIRMED, dto.getStatus());
        assertNull(dto.getBookingConfirmationCode());
        assertNull(dto.getUser());
        assertNull(dto.getId());
    }

    @Test
    void mapUserEntityToPublicUserDTO_OmitsContactFields() {
        User user = new User();
        user.setId(4L);
        user.setFirstName("Ada");
        user.setLastName("Lovelace");
        user.setEmail("ada@example.com");
        user.setPhoneNumber("555");
        user.setFullPhoneNumber("+1555");
        user.setRole("USER");

        UserDTO dto = Utils.mapUserEntityToPublicUserDTO(user);

        assertEquals(4L, dto.getId());
        assertEquals("Ada", dto.getFirstName());
        assertNull(dto.getEmail());
        assertNull(dto.getPhoneNumber());
        assertNull(dto.getRole());
    }

    @Test
    void mapReviewEntityToReviewDTO_ValidReview_ReturnsCorrectDTO() {
        // Arrange
        Review review = new Review();
        review.setId(1L);
        review.setRating(5);
        review.setComment("Excellent stay!");
        review.setCreatedAt(LocalDateTime.now());

        User user = new User();
        user.setId(1L);
        user.setEmail("user@example.com");
        review.setUser(user);

        Room room = new Room();
        room.setId(1L);
        room.setRoomType("Deluxe");
        review.setRoom(room);

        // Act
        ReviewDTO reviewDTO = Utils.mapReviewEntityToReviewDTO(review);

        // Assert
        assertEquals(review.getId(), reviewDTO.getId());
        assertEquals(review.getRating(), reviewDTO.getRating());
        assertEquals(review.getComment(), reviewDTO.getComment());
        assertEquals(review.getCreatedAt(), reviewDTO.getCreatedAt());
        assertNotNull(reviewDTO.getUser());
        assertNotNull(reviewDTO.getRoom());
    }

    @Test
    void mapUserListEntityToUserListDTO_ValidList_ReturnsCorrectList() {
        // Arrange
        User user1 = new User();
        user1.setId(1L);
        user1.setEmail("user1@example.com");

        User user2 = new User();
        user2.setId(2L);
        user2.setEmail("user2@example.com");

        List<User> userList = Arrays.asList(user1, user2);

        // Act
        List<UserDTO> userDTOList = Utils.mapUserListEntityToUserListDTO(userList);

        // Assert
        assertEquals(2, userDTOList.size());
        assertEquals(user1.getId(), userDTOList.get(0).getId());
        assertEquals(user1.getEmail(), userDTOList.get(0).getEmail());
        assertEquals(user2.getId(), userDTOList.get(1).getId());
        assertEquals(user2.getEmail(), userDTOList.get(1).getEmail());
    }

    @Test
    void mapBookingListPlusRoomsAndUsers_IncludesGuestAndListing() {
        User guest = new User();
        guest.setId(9L);
        guest.setFirstName("Anna");
        guest.setLastName("Guest");
        guest.setEmail("anna@example.com");
        guest.setPhoneNumber("11111111");
        guest.setCountryCode("+374");
        guest.setFullPhoneNumber("+37411111111");

        Room room = new Room();
        room.setId(11L);
        room.setHotelName("My House");
        room.setPropertyKind(PropertyKind.HOUSE);
        room.setRoomType("House");

        Booking booking = new Booking();
        booking.setId(21L);
        booking.setBookingConfirmationCode("HOST1");
        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setCheckInDate(LocalDate.of(2026, 10, 10));
        booking.setCheckOutDate(LocalDate.of(2026, 10, 12));
        booking.setUser(guest);
        booking.setRoom(room);

        List<BookingDTO> list = Utils.mapBookingListEntityToBookingListDTOPlusRoomsAndUsers(List.of(booking));

        assertEquals(1, list.size());
        assertEquals("Anna", list.get(0).getUser().getFirstName());
        assertEquals("anna@example.com", list.get(0).getUser().getEmail());
        assertEquals("+37411111111", list.get(0).getUser().getFullPhoneNumber());
        assertEquals("My House", list.get(0).getRoom().getHotelName());
        assertEquals(PropertyKind.HOUSE, list.get(0).getRoom().getPropertyKind());
        assertTrue(Utils.mapBookingListEntityToBookingListDTOPlusRoomsAndUsers(List.of()).isEmpty());
    }
} 