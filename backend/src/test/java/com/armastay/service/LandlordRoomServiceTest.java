package com.armastay.service;

import com.armastay.dto.ImageOrderItem;
import com.armastay.dto.ImageReorderRequest;
import com.armastay.dto.ListingCalendarDTO;
import com.armastay.dto.Response;
import com.armastay.dto.RoomDTO;
import com.armastay.dto.StayBlockDTO;
import com.armastay.dto.StayBlockRequest;
import com.armastay.dto.StayRuleFields;
import com.armastay.entity.Booking;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.Room;
import com.armastay.entity.RoomImage;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.entity.StayBlock;
import com.armastay.entity.StayBlockReason;
import com.armastay.entity.User;
import com.armastay.repository.BookingRepository;
import com.armastay.repository.HostThreadMessageRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.repository.StayBlockRepository;
import com.armastay.service.implementations.LandlordRoomService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LandlordRoomServiceTest {

    @Mock
    private RoomRepository roomRepository;
    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private StayBlockRepository stayBlockRepository;
    @Mock
    private HostThreadMessageRepository hostThreadMessageRepository;
    @Mock
    private CloudinaryService cloudinaryService;
    @Mock
    private com.armastay.repository.RoomProtectionLogRepository protectionLogRepository;

    @InjectMocks
    private LandlordRoomService landlordRoomService;

    private User landlord;
    private MultipartFile photo;

    @BeforeEach
    void setUp() {
        landlord = new User();
        landlord.setId(5L);
        landlord.setEmail("host@example.com");
        landlord.setRole("LANDLORD");

        photo = new MockMultipartFile(
                "photos", "house.jpg", "image/jpeg", new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xD9});
    }

    @Test
    void eventProtectionSwitchKeepsTheListingPublishedAndIsLogged() {
        Room room = new Room();
        room.setId(8L);
        room.setOwner(landlord);
        room.setModerationStatus(com.armastay.entity.RoomModerationStatus.APPROVED);
        org.mockito.Mockito.when(roomRepository.findByIdAndOwnerIdWithImages(8L, 5L)).thenReturn(java.util.Optional.of(room));

        Response on = landlordRoomService.setEventProtection(landlord, 8L, true);
        org.junit.jupiter.api.Assertions.assertEquals(200, on.getStatusCode());
        org.junit.jupiter.api.Assertions.assertTrue(room.isEventProtection());
        org.junit.jupiter.api.Assertions.assertEquals(com.armastay.entity.RoomModerationStatus.APPROVED,
                room.getModerationStatus(), "no re-moderation");
        org.junit.jupiter.api.Assertions.assertTrue(on.getRoom().isEventProtection());
        org.mockito.ArgumentCaptor<com.armastay.entity.RoomProtectionLog> logged =
                org.mockito.ArgumentCaptor.forClass(com.armastay.entity.RoomProtectionLog.class);
        org.mockito.Mockito.verify(protectionLogRepository).save(logged.capture());
        org.junit.jupiter.api.Assertions.assertTrue(logged.getValue().isEnabled());
        org.junit.jupiter.api.Assertions.assertEquals(5L, logged.getValue().getChangedBy());

        landlordRoomService.setEventProtection(landlord, 8L, true);
        org.mockito.Mockito.verify(protectionLogRepository, org.mockito.Mockito.times(1)).save(org.mockito.ArgumentMatchers.any());

        landlordRoomService.setEventProtection(landlord, 8L, false);
        org.junit.jupiter.api.Assertions.assertFalse(room.isEventProtection());
        org.mockito.Mockito.verify(protectionLogRepository, org.mockito.Mockito.times(2)).save(org.mockito.ArgumentMatchers.any());

        org.mockito.Mockito.when(roomRepository.findByIdAndOwnerIdWithImages(9L, 5L)).thenReturn(java.util.Optional.empty());
        org.junit.jupiter.api.Assertions.assertEquals(404, landlordRoomService.setEventProtection(landlord, 9L, true).getStatusCode(),
                "not the host's listing");
    }

    @Test
    void getMyRooms_ShowsNextArrivalAndUnreadWithoutMessageText() {
        Room sevan = new Room();
        sevan.setId(8L);
        sevan.setHotelName("Sevan Lakeside House");
        Room empty = new Room();
        empty.setId(9L);
        empty.setHotelName("Empty House");
        when(roomRepository.findByOwnerIdOrderByIdDesc(5L)).thenReturn(List.of(sevan, empty));
        when(bookingRepository.findNextCheckInByOwner(eq(5L), any(LocalDate.class)))
                .thenReturn(List.<Object[]>of(new Object[] {8L, LocalDate.of(2026, 10, 31)}));
        when(hostThreadMessageRepository.countUnreadForHostByRoom(5L))
                .thenReturn(List.<Object[]>of(new Object[] {8L, 2L}));

        Response response = landlordRoomService.getMyRooms(landlord);

        RoomDTO withStay = response.getRoomList().get(0);
        RoomDTO withoutStay = response.getRoomList().get(1);
        assertEquals(LocalDate.of(2026, 10, 31), withStay.getNextCheckIn());
        assertEquals(2L, withStay.getUnreadMessages());
        assertNull(withoutStay.getNextCheckIn());
        assertEquals(0L, withoutStay.getUnreadMessages());
    }

    @Test
    void createRoom_AlwaysPendingAndOwned() {
        when(cloudinaryService.uploadImageDetailed(any())).thenReturn(new CloudinaryUploadResult("http://cdn/1.jpg", "pid-1"));
        when(roomRepository.save(any(Room.class))).thenAnswer(invocation -> {
            Room room = invocation.getArgument(0);
            room.setId(11L);
            return room;
        });

        Response response = landlordRoomService.createRoom(
                landlord, new MultipartFile[]{photo}, "Deluxe", new BigDecimal("80.00"),
                "Nice house", "12 Main", "Yerevan", 40.1, 44.5, 2, 1, "My House", 2, 0, "HOUSE", StayRuleFields.none()
        );

        assertEquals(200, response.getStatusCode());
        ArgumentCaptor<Room> captor = ArgumentCaptor.forClass(Room.class);
        verify(roomRepository).save(captor.capture());
        Room saved = captor.getValue();
        assertEquals(RoomModerationStatus.PENDING, saved.getModerationStatus());
        assertEquals(landlord, saved.getOwner());
        assertEquals(2, saved.getApartmentRooms());
        assertEquals(com.armastay.entity.PropertyKind.HOUSE, saved.getPropertyKind());
        assertEquals("House", saved.getRoomType());
        assertEquals(3, saved.getMinNights());
        assertEquals(1, saved.getImages().size());
        assertTrue(saved.getImages().get(0).isPrimary());
        assertEquals("http://cdn/1.jpg", saved.getRoomPhotoUrl());
        assertEquals(RoomModerationStatus.PENDING, response.getRoom().getModerationStatus());
    }

    @Test
    void createRoom_HouseStayRulesFromFormIgnoresDeluxe() {
        when(cloudinaryService.uploadImageDetailed(any())).thenReturn(new CloudinaryUploadResult("http://cdn/1.jpg", "pid-1"));
        when(roomRepository.save(any(Room.class))).thenAnswer(invocation -> invocation.getArgument(0));

        StayRuleFields rules = new StayRuleFields("16:00", "10:00", 5, "STRICT", new BigDecimal("120.00"));
        landlordRoomService.createRoom(
                landlord, new MultipartFile[]{photo}, "Deluxe", new BigDecimal("80.00"),
                "Nice house", "12 Main", "Yerevan", 40.1, 44.5, 2, 1, "My House", 2, 0, "HOUSE", rules
        );

        ArgumentCaptor<Room> captor = ArgumentCaptor.forClass(Room.class);
        verify(roomRepository).save(captor.capture());
        Room saved = captor.getValue();
        assertEquals("House", saved.getRoomType());
        assertEquals(5, saved.getMinNights());
        assertEquals(java.time.LocalTime.of(16, 0), saved.getCheckInTime());
        assertEquals(java.time.LocalTime.of(10, 0), saved.getCheckOutTime());
        assertEquals(com.armastay.entity.CancellationPolicy.STRICT, saved.getCancellationPolicy());
        assertEquals(0, new BigDecimal("120.00").compareTo(saved.getSecurityDeposit()));
    }

    @Test
    void createRoom_RequiresPhoto() {
        Response response = landlordRoomService.createRoom(
                landlord, new MultipartFile[]{}, "Deluxe", new BigDecimal("80.00"),
                "Nice house", "12 Main", "Yerevan", null, null, 2, 1, "My House", 1, 0, "HOUSE", StayRuleFields.none()
        );

        assertEquals(400, response.getStatusCode());
        verify(roomRepository, never()).save(any(Room.class));
    }

    @Test
    void getMyRoom_NotOwnerReturns404() {
        when(roomRepository.findByIdAndOwnerIdWithImages(7L, 5L)).thenReturn(Optional.empty());

        Response response = landlordRoomService.getMyRoom(landlord, 7L);

        assertEquals(404, response.getStatusCode());
        assertEquals("Room Not Found", response.getMessage());
    }

    @Test
    void getCalendar_ReturnsOccupiedNightsForOwnedListing() {
        Room room = ownedRoom();
        Booking confirmed = new Booking();
        confirmed.setCheckInDate(LocalDate.of(2026, 9, 10));
        confirmed.setCheckOutDate(LocalDate.of(2026, 9, 12));
        confirmed.setStatus(BookingStatus.CONFIRMED);
        confirmed.setCreatedAt(Instant.now());
        Booking upcoming = new Booking();
        LocalDate upcomingIn = LocalDate.now().plusMonths(2).withDayOfMonth(1);
        upcoming.setCheckInDate(upcomingIn);
        upcoming.setCheckOutDate(upcomingIn.plusDays(2));
        upcoming.setStatus(BookingStatus.CONFIRMED);
        upcoming.setCreatedAt(Instant.now());
        upcoming.setBookingConfirmationCode("NEXT-HOST");
        when(roomRepository.findByIdAndOwnerIdWithImages(11L, 5L)).thenReturn(Optional.of(room));
        when(bookingRepository.findByRoomId(11L)).thenReturn(List.of(confirmed, upcoming));
        when(stayBlockRepository.findByRoomIdOrderByStartDateAsc(11L)).thenReturn(List.of());

        Response response = landlordRoomService.getCalendar(landlord, 11L, 2026, 9);

        assertEquals(200, response.getStatusCode());
        ListingCalendarDTO calendar = (ListingCalendarDTO) response.getData();
        assertEquals(11L, calendar.getRoomId());
        assertEquals(2026, calendar.getYear());
        assertEquals(9, calendar.getMonth());
        assertEquals(List.of("2026-09-10", "2026-09-11"), calendar.getOccupiedDates());
        assertEquals(1, calendar.getStays().size());
        assertEquals(2, calendar.getOccupiedNightCount());
        assertEquals(30, calendar.getNightsInMonth());
        assertEquals(6.7, calendar.getOccupancyPercent());
        assertTrue(calendar.getUpcomingCheckIns().stream()
                .anyMatch(stay -> "NEXT-HOST".equals(stay.getBookingConfirmationCode())));
        assertTrue(calendar.getUpcomingCheckIns().stream()
                .noneMatch(stay -> stay.getCheckInDate().isBefore(LocalDate.now())));
        assertEquals(List.of(), calendar.getBlockedDates());
    }

    @Test
    void closeDates_SavesRenovationRange() {
        Room room = ownedRoom();
        when(roomRepository.findByIdAndOwnerIdWithImages(11L, 5L)).thenReturn(Optional.of(room));
        when(roomRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(room));
        when(bookingRepository.findByRoomId(11L)).thenReturn(List.of());
        when(stayBlockRepository.existsOverlapping(eq(11L), any(), any())).thenReturn(false);
        when(stayBlockRepository.save(any(StayBlock.class))).thenAnswer(invocation -> {
            StayBlock block = invocation.getArgument(0);
            block.setId(44L);
            return block;
        });
        StayBlockRequest request = new StayBlockRequest();
        request.setStartDate(LocalDate.now().plusDays(3));
        request.setEndDate(LocalDate.now().plusDays(10));
        request.setReason("RENOVATION");

        Response response = landlordRoomService.closeDates(landlord, 11L, request);

        assertEquals(200, response.getStatusCode());
        StayBlockDTO saved = (StayBlockDTO) response.getData();
        assertEquals(44L, saved.getId());
        assertEquals(StayBlockReason.RENOVATION, saved.getReason());
        assertEquals(7, saved.getNightCount());
        ArgumentCaptor<StayBlock> captor = ArgumentCaptor.forClass(StayBlock.class);
        verify(stayBlockRepository).save(captor.capture());
        assertEquals(request.getStartDate(), captor.getValue().getStartDate());
        assertEquals(request.getEndDate(), captor.getValue().getEndDate());
    }

    @Test
    void closeDates_RejectsOverlapWithBooking() {
        Room room = ownedRoom();
        Booking confirmed = new Booking();
        confirmed.setCheckInDate(LocalDate.now().plusDays(4));
        confirmed.setCheckOutDate(LocalDate.now().plusDays(6));
        confirmed.setStatus(BookingStatus.CONFIRMED);
        confirmed.setCreatedAt(Instant.now());
        when(roomRepository.findByIdAndOwnerIdWithImages(11L, 5L)).thenReturn(Optional.of(room));
        when(roomRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(room));
        when(bookingRepository.findByRoomId(11L)).thenReturn(List.of(confirmed));
        StayBlockRequest request = new StayBlockRequest();
        request.setStartDate(LocalDate.now().plusDays(3));
        request.setEndDate(LocalDate.now().plusDays(8));
        request.setReason("RENOVATION");

        Response response = landlordRoomService.closeDates(landlord, 11L, request);

        assertEquals(400, response.getStatusCode());
        assertEquals("Those nights already have a booking", response.getMessage());
        verify(stayBlockRepository, never()).save(any(StayBlock.class));
    }

    @Test
    void getCalendar_NotOwnerReturns404() {
        when(roomRepository.findByIdAndOwnerIdWithImages(7L, 5L)).thenReturn(Optional.empty());

        Response response = landlordRoomService.getCalendar(landlord, 7L, 2026, 9);

        assertEquals(404, response.getStatusCode());
        assertEquals("Room Not Found", response.getMessage());
    }

    @Test
    void getIncomingBookings_ReturnsBookingsForOwnedRooms() {
        Booking incoming = new Booking();
        incoming.setId(21L);
        incoming.setBookingConfirmationCode("HOST1");
        incoming.setStatus(BookingStatus.CONFIRMED);
        incoming.setCheckInDate(LocalDate.of(2026, 10, 10));
        incoming.setCheckOutDate(LocalDate.of(2026, 10, 12));
        User guest = new User();
        guest.setId(9L);
        guest.setFirstName("Anna");
        guest.setLastName("Guest");
        guest.setEmail("anna@example.com");
        incoming.setUser(guest);
        incoming.setRoom(ownedRoom());
        when(bookingRepository.findIncomingByOwnerId(5L)).thenReturn(List.of(incoming));

        Response response = landlordRoomService.getIncomingBookings(landlord);

        assertEquals(200, response.getStatusCode());
        assertEquals(1, response.getBookingList().size());
        assertEquals("HOST1", response.getBookingList().get(0).getBookingConfirmationCode());
        assertEquals("Anna", response.getBookingList().get(0).getUser().getFirstName());
        assertEquals("My House", response.getBookingList().get(0).getRoom().getHotelName());
    }

    @Test
    void getIncomingBookings_EmptyListStillSucceeds() {
        when(bookingRepository.findIncomingByOwnerId(5L)).thenReturn(List.of());

        Response response = landlordRoomService.getIncomingBookings(landlord);

        assertEquals(200, response.getStatusCode());
        assertTrue(response.getBookingList() == null || response.getBookingList().isEmpty());
    }

    @Test
    void updateRoom_ResetsToPending() {
        Room room = ownedRoom();
        room.setModerationStatus(RoomModerationStatus.APPROVED);
        when(roomRepository.findByIdAndOwnerIdWithImages(11L, 5L)).thenReturn(Optional.of(room));
        when(roomRepository.save(any(Room.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Response response = landlordRoomService.updateRoom(
                landlord, 11L, "Updated", null, new BigDecimal("90.00"),
                null, null, null, null, null, null, null, 3, null, StayRuleFields.none()
        );

        assertEquals(200, response.getStatusCode());
        assertEquals(RoomModerationStatus.PENDING, response.getRoom().getModerationStatus());
        assertEquals("Updated", response.getRoom().getRoomDescription());
    }

    @Test
    void deleteRoom_BlockedWhenBookingsExist() {
        Room room = ownedRoom();
        when(roomRepository.findByIdAndOwnerIdWithImages(11L, 5L)).thenReturn(Optional.of(room));
        when(bookingRepository.existsByRoomIdAndStatusNot(11L, com.armastay.entity.BookingStatus.CANCELLED)).thenReturn(true);

        Response response = landlordRoomService.deleteRoom(landlord, 11L);

        assertEquals(400, response.getStatusCode());
        assertEquals("Cannot delete listing with existing bookings", response.getMessage());
        verify(roomRepository, never()).delete(any(Room.class));
    }

    @Test
    void deleteImage_CannotRemoveLastPhoto() {
        Room room = ownedRoom();
        when(roomRepository.findByIdAndOwnerIdWithImages(11L, 5L)).thenReturn(Optional.of(room));

        Response response = landlordRoomService.deleteImage(landlord, 11L, 1L);

        assertEquals(400, response.getStatusCode());
        assertEquals("Cannot delete the last photo", response.getMessage());
    }

    @Test
    void setPrimaryImage_UpdatesRoomPhotoUrl() {
        Room room = ownedRoom();
        RoomImage second = new RoomImage();
        second.setId(2L);
        second.setUrl("http://cdn/2.jpg");
        second.setDisplayOrder(1);
        second.setPrimary(false);
        room.addImage(second);
        when(roomRepository.findByIdAndOwnerIdWithImages(11L, 5L)).thenReturn(Optional.of(room));
        when(roomRepository.save(any(Room.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Response response = landlordRoomService.setPrimaryImage(landlord, 11L, 2L);

        assertEquals(200, response.getStatusCode());
        assertEquals("http://cdn/2.jpg", response.getRoom().getRoomPhotoUrl());
        assertTrue(room.getImages().stream().filter(image -> image.getId() == 2L).findFirst().orElseThrow().isPrimary());
        assertFalse(room.getImages().stream().filter(image -> image.getId() == 1L).findFirst().orElseThrow().isPrimary());
    }

    @Test
    void reorderImages_UpdatesDisplayOrder() {
        Room room = ownedRoom();
        RoomImage second = new RoomImage();
        second.setId(2L);
        second.setUrl("http://cdn/2.jpg");
        second.setDisplayOrder(1);
        room.addImage(second);
        when(roomRepository.findByIdAndOwnerIdWithImages(11L, 5L)).thenReturn(Optional.of(room));
        when(roomRepository.save(any(Room.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ImageReorderRequest request = new ImageReorderRequest();
        ImageOrderItem first = new ImageOrderItem();
        first.setImageId(1L);
        first.setDisplayOrder(1);
        ImageOrderItem secondItem = new ImageOrderItem();
        secondItem.setImageId(2L);
        secondItem.setDisplayOrder(0);
        request.getImages().add(first);
        request.getImages().add(secondItem);

        Response response = landlordRoomService.reorderImages(landlord, 11L, request);

        assertEquals(200, response.getStatusCode());
        assertEquals(1, room.getImages().stream().filter(image -> image.getId() == 1L).findFirst().orElseThrow().getDisplayOrder());
        assertEquals(0, room.getImages().stream().filter(image -> image.getId() == 2L).findFirst().orElseThrow().getDisplayOrder());
        assertEquals(RoomModerationStatus.APPROVED, room.getModerationStatus());
    }

    private Room ownedRoom() {
        Room room = new Room();
        room.setId(11L);
        room.setOwner(landlord);
        room.setHotelName("My House");
        room.setRoomType("Deluxe");
        room.setModerationStatus(RoomModerationStatus.APPROVED);
        RoomImage image = new RoomImage();
        image.setId(1L);
        image.setUrl("http://cdn/1.jpg");
        image.setPrimary(true);
        image.setDisplayOrder(0);
        room.addImage(image);
        room.setRoomPhotoUrl(image.getUrl());
        return room;
    }
}
