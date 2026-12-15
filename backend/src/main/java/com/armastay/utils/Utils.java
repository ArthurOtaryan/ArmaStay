package com.armastay.utils;

import com.armastay.ai.support.CityGeoCatalog;
import com.armastay.booking.StayClosedDates;
import com.armastay.dto.BookingDTO;
import com.armastay.dto.ChatMessageDTO;
import com.armastay.dto.ConversationDTO;
import com.armastay.dto.RoomDTO;
import com.armastay.dto.RoomImageDTO;
import com.armastay.dto.UserDTO;
import com.armastay.entity.Booking;
import com.armastay.entity.ChatMessage;
import com.armastay.entity.Conversation;
import com.armastay.entity.Room;
import com.armastay.entity.RoomImage;
import com.armastay.entity.User;
import com.armastay.dto.ReviewDTO;
import com.armastay.entity.Review;
import org.hibernate.Hibernate;

import java.security.SecureRandom;
import java.util.List;
import java.util.stream.Collectors;

public class Utils {

    private static final String ALPHANUMERIC_STRING = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
    private static final SecureRandom secureRandom = new SecureRandom();


    public static String generateRandomConfirmationCode(int length) {
        StringBuilder stringBuilder = new StringBuilder();
        for (int i = 0; i < length; i++) {
            int randomIndex = secureRandom.nextInt(ALPHANUMERIC_STRING.length());
            char randomChar = ALPHANUMERIC_STRING.charAt(randomIndex);
            stringBuilder.append(randomChar);
        }
        return stringBuilder.toString();
    }


    public static UserDTO mapUserEntityToUserDTO(User user) {
        UserDTO userDTO = new UserDTO();

        userDTO.setId(user.getId());
        userDTO.setFirstName(user.getFirstName());
        userDTO.setLastName(user.getLastName());
        userDTO.setEmail(user.getEmail());
        userDTO.setCountryCode(user.getCountryCode());
        userDTO.setPhoneNumber(user.getPhoneNumber());
        userDTO.setFullPhoneNumber(user.getFullPhoneNumber());
        userDTO.setRole(user.getRole());
        userDTO.setProfilePhotoUrl(user.getProfilePhotoUrl());
        return userDTO;
    }

    public static UserDTO mapUserEntityToPublicUserDTO(User user) {
        UserDTO userDTO = new UserDTO();
        userDTO.setId(user.getId());
        userDTO.setFirstName(user.getFirstName());
        userDTO.setLastName(user.getLastName());
        userDTO.setProfilePhotoUrl(user.getProfilePhotoUrl());
        return userDTO;
    }

    /** Public listing card: never carries the host's e-mail, even if the owner is loaded. */
    public static RoomDTO mapRoomEntityToRoomDTO(Room room) {
        return mapRoomEntityToRoomDTO(room, false);
    }

    /** Moderation view for admins: includes the host's e-mail. */
    public static RoomDTO mapRoomEntityToAdminRoomDTO(Room room) {
        return mapRoomEntityToRoomDTO(room, true);
    }

    public static List<RoomDTO> mapRoomListEntityToAdminRoomListDTO(List<Room> roomList) {
        return roomList.stream().map(Utils::mapRoomEntityToAdminRoomDTO).collect(Collectors.toList());
    }

    private static RoomDTO mapRoomEntityToRoomDTO(Room room, boolean includeOwnerContact) {
        RoomDTO roomDTO = new RoomDTO();

        roomDTO.setId(room.getId());
        roomDTO.setRoomType(room.getRoomType());
        roomDTO.setRoomPrice(room.getRoomPrice());
        roomDTO.setRoomPhotoUrl(room.getRoomPhotoUrl());
        roomDTO.setRoomDescription(room.getRoomDescription());
        roomDTO.setEventProtection(room.isEventProtection());
        roomDTO.setAddress(room.getAddress());
        roomDTO.setCity(room.getCity());
        copyStayGeo(room, roomDTO);
        roomDTO.setLatitude(room.getLatitude());
        roomDTO.setLongitude(room.getLongitude());
        roomDTO.setMaxAdults(room.getMaxAdults());
        roomDTO.setMaxChildren(room.getMaxChildren());
        roomDTO.setApartmentRooms(room.getApartmentRooms());
        copyHotelFields(room, roomDTO);
        roomDTO.setPropertyKind(room.getPropertyKind());
        copyHouseStayFields(room, roomDTO);
        copyModeration(room, roomDTO);
        mapRoomImagesIfLoaded(room, roomDTO);
        mapRoomOwnerIfLoaded(room, roomDTO, includeOwnerContact);
        return roomDTO;
    }

    public static BookingDTO mapBookingEntityToBookingDTO(Booking booking) {
        BookingDTO bookingDTO = new BookingDTO();
        bookingDTO.setId(booking.getId());
        bookingDTO.setCheckInDate(booking.getCheckInDate());
        bookingDTO.setCheckOutDate(booking.getCheckOutDate());
        bookingDTO.setNumOfAdults(booking.getNumOfAdults());
        bookingDTO.setNumOfChildren(booking.getNumOfChildren());
        bookingDTO.setTotalNumOfGuest(booking.getTotalNumOfGuest());
        bookingDTO.setBookingConfirmationCode(booking.getBookingConfirmationCode());
        bookingDTO.setTotalPrice(booking.getTotalPrice());
        bookingDTO.setDiscount(booking.getDiscount());
        bookingDTO.setStatus(booking.getStatus());
        bookingDTO.setLinkedEventId(booking.getLinkedEventId());
        bookingDTO.setEventProtected(booking.isEventProtected());
        bookingDTO.setCreatedAt(booking.getCreatedAt());
        return bookingDTO;
    }

    public static BookingDTO mapBookingEntityToPublicOccupancyDTO(Booking booking) {
        BookingDTO bookingDTO = new BookingDTO();
        bookingDTO.setCheckInDate(booking.getCheckInDate());
        bookingDTO.setCheckOutDate(booking.getCheckOutDate());
        bookingDTO.setStatus(booking.getStatus());
        bookingDTO.setLinkedEventId(booking.getLinkedEventId());
        bookingDTO.setEventProtected(booking.isEventProtected());
        bookingDTO.setCreatedAt(booking.getCreatedAt());
        return bookingDTO;
    }

    public static RoomDTO mapRoomEntityToRoomDTOPlusBookings(Room room) {
        return mapRoomEntityToRoomDTOPlusBookings(room, room.getBookings());
    }

    /** {@code bookings} is the stay list for the calendar; only nights still blocked are kept. */
    public static RoomDTO mapRoomEntityToRoomDTOPlusBookings(Room room, List<Booking> bookings) {
        RoomDTO roomDTO = new RoomDTO();

        roomDTO.setId(room.getId());
        roomDTO.setRoomType(room.getRoomType());
        roomDTO.setRoomPrice(room.getRoomPrice());
        roomDTO.setRoomPhotoUrl(room.getRoomPhotoUrl());
        roomDTO.setRoomDescription(room.getRoomDescription());
        roomDTO.setEventProtection(room.isEventProtection());
        roomDTO.setAddress(room.getAddress());
        roomDTO.setCity(room.getCity());
        copyStayGeo(room, roomDTO);
        roomDTO.setLatitude(room.getLatitude());
        roomDTO.setLongitude(room.getLongitude());
        roomDTO.setMaxAdults(room.getMaxAdults());
        roomDTO.setMaxChildren(room.getMaxChildren());
        roomDTO.setApartmentRooms(room.getApartmentRooms());
        copyHotelFields(room, roomDTO);
        roomDTO.setPropertyKind(room.getPropertyKind());
        copyHouseStayFields(room, roomDTO);
        copyModeration(room, roomDTO);
        mapRoomImagesIfLoaded(room, roomDTO);
        mapRoomOwnerIfLoaded(room, roomDTO, false);

        if (bookings != null) {
            // Public page: only nights that are still blocked. Past and cancelled stays would
            // expose the listing's booking history.
            java.time.LocalDate today = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Yerevan"));
            roomDTO.setBookings(bookings.stream()
                    .filter(Booking::occupiesDates)
                    .filter(booking -> booking.getCheckOutDate() != null && booking.getCheckOutDate().isAfter(today))
                    .map(Utils::mapBookingEntityToPublicOccupancyDTO)
                    .collect(Collectors.toList()));
        }
        mapStayBlocksIfLoaded(room, roomDTO);
        return roomDTO;
    }

    public static BookingDTO mapBookingEntityToBookingDTOPlusBookedRooms(Booking booking, boolean mapUser) {
        return mapBookingEntityToBookingDTOPlusBookedRooms(booking, mapUser, false);
    }

    public static BookingDTO mapBookingEntityToBookingDTOPlusBookedRooms(Booking booking, boolean mapUser, boolean publicGuest) {
        BookingDTO bookingDTO = mapBookingEntityToBookingDTO(booking);
        if (mapUser && booking.getUser() != null) {
            bookingDTO.setUser(publicGuest
                    ? Utils.mapUserEntityToPublicUserDTO(booking.getUser())
                    : Utils.mapUserEntityToUserDTO(booking.getUser()));
        }
        if (booking.getRoom() != null) {
            RoomDTO roomDTO = new RoomDTO();
            roomDTO.setId(booking.getRoom().getId());
            roomDTO.setRoomType(booking.getRoom().getRoomType());
            roomDTO.setRoomPrice(booking.getRoom().getRoomPrice());
            roomDTO.setRoomPhotoUrl(booking.getRoom().getRoomPhotoUrl());
            roomDTO.setRoomDescription(booking.getRoom().getRoomDescription());
            roomDTO.setAddress(booking.getRoom().getAddress());
            roomDTO.setCity(booking.getRoom().getCity());
            copyStayGeo(booking.getRoom(), roomDTO);
            roomDTO.setLatitude(booking.getRoom().getLatitude());
            roomDTO.setLongitude(booking.getRoom().getLongitude());
            roomDTO.setMaxAdults(booking.getRoom().getMaxAdults());
            roomDTO.setMaxChildren(booking.getRoom().getMaxChildren());
            roomDTO.setApartmentRooms(booking.getRoom().getApartmentRooms());
            copyHotelFields(booking.getRoom(), roomDTO);
            roomDTO.setPropertyKind(booking.getRoom().getPropertyKind());
            copyHouseStayFields(booking.getRoom(), roomDTO);
            mapRoomOwnerIdIfLoaded(booking.getRoom(), roomDTO);
            bookingDTO.setRoom(roomDTO);
        }
        return bookingDTO;
    }

    /** Confirmation lookup for someone who is not the guest and not an admin. */
    public static BookingDTO mapBookingEntityToPublicConfirmationDTO(Booking booking) {
        BookingDTO bookingDTO = new BookingDTO();
        bookingDTO.setBookingConfirmationCode(booking.getBookingConfirmationCode());
        bookingDTO.setStatus(booking.getStatus());
        bookingDTO.setLinkedEventId(booking.getLinkedEventId());
        bookingDTO.setEventProtected(booking.isEventProtected());
        bookingDTO.setCheckInDate(booking.getCheckInDate());
        bookingDTO.setCheckOutDate(booking.getCheckOutDate());
        if (booking.getRoom() == null) {
            return bookingDTO;
        }
        RoomDTO roomDTO = new RoomDTO();
        roomDTO.setRoomType(booking.getRoom().getRoomType());
        copyHotelFields(booking.getRoom(), roomDTO);
        roomDTO.setPropertyKind(booking.getRoom().getPropertyKind());
        bookingDTO.setRoom(roomDTO);
        return bookingDTO;
    }

    public static UserDTO mapUserEntityToUserDTOPlusUserBookingsAndRoom(User user) {
        UserDTO userDTO = mapUserEntityToUserDTO(user);

        if (!user.getBookings().isEmpty()) {
            userDTO.setBookings(user.getBookings().stream().map(booking -> mapBookingEntityToBookingDTOPlusBookedRooms(booking, false)).collect(Collectors.toList()));
        }
        return userDTO;
    }


    public static List<UserDTO> mapUserListEntityToUserListDTO(List<User> userList) {
        return userList.stream().map(Utils::mapUserEntityToUserDTO).collect(Collectors.toList());
    }

    public static List<RoomDTO> mapRoomListEntityToRoomListDTO(List<Room> roomList) {
        return roomList.stream().map(Utils::mapRoomEntityToRoomDTO).collect(Collectors.toList());
    }

    public static List<BookingDTO> mapBookingListEntityToBookingListDTO(List<Booking> bookingList) {
        return bookingList.stream().map(Utils::mapBookingEntityToBookingDTO).collect(Collectors.toList());
    }

    public static List<BookingDTO> mapBookingListEntityToBookingListDTOPlusRoomsAndUsers(List<Booking> bookingList) {
        if (bookingList == null || bookingList.isEmpty()) {
            return List.of();
        }
        return bookingList.stream()
                .map(booking -> mapBookingEntityToBookingDTOPlusBookedRooms(booking, true))
                .collect(Collectors.toList());
    }

    private static void mapStayBlocksIfLoaded(Room room, RoomDTO roomDTO) {
        if (room.getStayBlocks() == null || !Hibernate.isInitialized(room.getStayBlocks())) {
            return;
        }
        roomDTO.setStayBlocks(room.getStayBlocks().stream()
                .map(StayClosedDates::toDto)
                .collect(Collectors.toList()));
    }

    private static void mapRoomImagesIfLoaded(Room room, RoomDTO roomDTO) {
        if (room.getImages() == null || !Hibernate.isInitialized(room.getImages())) {
            return;
        }
        roomDTO.setImages(room.getImages().stream()
                .map(Utils::mapRoomImageEntityToRoomImageDTO)
                .collect(Collectors.toList()));
    }

    private static void copyModeration(Room room, RoomDTO roomDTO) {
        roomDTO.setModerationStatus(room.getModerationStatus());
        roomDTO.setModerationNote(room.getModerationNote());
    }

    private static void mapRoomOwnerIdIfLoaded(Room room, RoomDTO roomDTO) {
        if (room.getOwner() == null || !Hibernate.isInitialized(room.getOwner())) {
            return;
        }
        roomDTO.setOwnerId(room.getOwner().getId());
    }

    private static void mapRoomOwnerIfLoaded(Room room, RoomDTO roomDTO, boolean includeContact) {
        if (room.getOwner() == null || !Hibernate.isInitialized(room.getOwner())) {
            return;
        }
        User owner = room.getOwner();
        roomDTO.setOwnerId(owner.getId());
        roomDTO.setOwnerFirstName(owner.getFirstName());
        roomDTO.setOwnerLastName(owner.getLastName());
        if (includeContact) {
            roomDTO.setOwnerEmail(owner.getEmail());
        }
    }

    private static RoomImageDTO mapRoomImageEntityToRoomImageDTO(RoomImage image) {
        RoomImageDTO imageDTO = new RoomImageDTO();
        imageDTO.setId(image.getId());
        imageDTO.setUrl(image.getUrl());
        imageDTO.setDisplayOrder(image.getDisplayOrder());
        imageDTO.setPrimary(image.isPrimary());
        return imageDTO;
    }

    public static ReviewDTO mapReviewEntityToReviewDTO(Review review) {
        return mapReviewEntityToReviewDTO(review, false);
    }

    public static ReviewDTO mapReviewEntityToReviewDTO(Review review, boolean publicGuest) {
        ReviewDTO reviewDTO = new ReviewDTO();
        reviewDTO.setId(review.getId());
        reviewDTO.setRating(review.getRating());
        reviewDTO.setComment(review.getComment());
        reviewDTO.setCreatedAt(review.getCreatedAt());
        reviewDTO.setHostReply(review.getHostReply());
        reviewDTO.setHostReplyAt(review.getHostReplyAt());
        if (review.getUser() != null) {
            reviewDTO.setUser(publicGuest
                    ? Utils.mapUserEntityToPublicUserDTO(review.getUser())
                    : Utils.mapUserEntityToUserDTO(review.getUser()));
        }
        
        RoomDTO roomDTO = new RoomDTO();
        roomDTO.setId(review.getRoom().getId());
        roomDTO.setRoomType(review.getRoom().getRoomType());
        roomDTO.setRoomPrice(review.getRoom().getRoomPrice());
        roomDTO.setRoomPhotoUrl(review.getRoom().getRoomPhotoUrl());
        roomDTO.setRoomDescription(review.getRoom().getRoomDescription());
        roomDTO.setAddress(review.getRoom().getAddress());
        roomDTO.setCity(review.getRoom().getCity());
        roomDTO.setLatitude(review.getRoom().getLatitude());
        roomDTO.setLongitude(review.getRoom().getLongitude());
        reviewDTO.setRoom(roomDTO);
        
        return reviewDTO;
    }

    public static ConversationDTO mapConversationEntityToConversationDTO(Conversation conversation) {
        ConversationDTO conversationDTO = new ConversationDTO();
        conversationDTO.setId(conversation.getId());
        conversationDTO.setTitle(conversation.getTitle());
        conversationDTO.setCreatedAt(conversation.getCreatedAt());
        conversationDTO.setUpdatedAt(conversation.getUpdatedAt());
        return conversationDTO;
    }

    public static ChatMessageDTO mapChatMessageEntityToChatMessageDTO(ChatMessage message) {
        ChatMessageDTO messageDTO = new ChatMessageDTO();
        messageDTO.setId(message.getId());
        messageDTO.setConversationId(message.getConversation().getId());
        messageDTO.setRole(message.getRole());
        messageDTO.setContent(message.getContent());
        messageDTO.setToolName(message.getToolName());
        messageDTO.setCreatedAt(message.getCreatedAt());
        return messageDTO;
    }

    private static final CityGeoCatalog CITY_GEO_CATALOG = new CityGeoCatalog();

    private static void copyStayGeo(Room room, RoomDTO roomDTO) {
        if (room == null || roomDTO == null) {
            return;
        }
        CITY_GEO_CATALOG.findProfile(room.getCity()).ifPresent(profile -> {
            roomDTO.setMarz(profile.marz());
            roomDTO.setStayTags(profile.stayTags().stream().map(Enum::name).toList());
        });
    }

    private static void copyHouseStayFields(Room room, RoomDTO roomDTO) {
        if (room == null || roomDTO == null) {
            return;
        }
        roomDTO.setCheckInTime(room.getCheckInTime());
        roomDTO.setCheckOutTime(room.getCheckOutTime());
        roomDTO.setMinNights(room.getMinNights());
        roomDTO.setCancellationPolicy(room.getCancellationPolicy());
        roomDTO.setSecurityDeposit(room.getSecurityDeposit());
    }

    private static void copyHotelFields(Room room, RoomDTO roomDTO) {
        if (room == null || roomDTO == null) {
            return;
        }
        roomDTO.setHotelName(room.getHotelName());
        if (room.getHotel() != null && Hibernate.isInitialized(room.getHotel()) && room.getHotel().getId() != null) {
            roomDTO.setHotelId(room.getHotel().getId());
            if (room.getHotel().getName() != null && !room.getHotel().getName().isBlank()) {
                roomDTO.setHotelName(room.getHotel().getName());
            }
        }
    }

    public static RoomDTO mapSiblingRoom(Room room) {
        RoomDTO roomDTO = new RoomDTO();
        if (room == null) {
            return roomDTO;
        }
        roomDTO.setId(room.getId());
        roomDTO.setRoomType(room.getRoomType());
        roomDTO.setRoomPrice(room.getRoomPrice());
        roomDTO.setRoomPhotoUrl(room.getRoomPhotoUrl());
        copyHotelFields(room, roomDTO);
        copyStayGeo(room, roomDTO);
        roomDTO.setPropertyKind(room.getPropertyKind());
        return roomDTO;
    }

}


