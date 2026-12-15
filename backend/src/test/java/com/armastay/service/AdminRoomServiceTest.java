package com.armastay.service;

import com.armastay.dto.ListingCalendarDTO;
import com.armastay.dto.Response;
import com.armastay.entity.Booking;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.Room;
import com.armastay.entity.RoomImage;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.entity.User;
import com.armastay.repository.BookingRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.repository.StayBlockRepository;
import com.armastay.service.implementations.AdminRoomService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminRoomServiceTest {

    @Mock
    private RoomRepository roomRepository;
    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private StayBlockRepository stayBlockRepository;
    @Mock
    private CloudinaryService cloudinaryService;

    @InjectMocks
    private AdminRoomService adminRoomService;

    private Room pendingRoom;

    @BeforeEach
    void setUp() {
        User owner = new User();
        owner.setId(5L);
        owner.setEmail("host@example.com");
        owner.setFirstName("Host");
        owner.setLastName("Owner");
        owner.setRole("LANDLORD");

        pendingRoom = new Room();
        pendingRoom.setId(11L);
        pendingRoom.setHotelName("My House");
        pendingRoom.setRoomType("Deluxe");
        pendingRoom.setModerationStatus(RoomModerationStatus.PENDING);
        pendingRoom.setOwner(owner);
        RoomImage image = new RoomImage();
        image.setId(1L);
        image.setUrl("http://cdn/1.jpg");
        image.setCloudinaryPublicId("pid-1");
        image.setPrimary(true);
        pendingRoom.addImage(image);
        pendingRoom.setRoomPhotoUrl(image.getUrl());
    }

    @Test
    void getPendingRooms_ReturnsOnlyPending() {
        when(roomRepository.findForModerationByStatus(RoomModerationStatus.PENDING))
                .thenReturn(List.of(pendingRoom));

        Response response = adminRoomService.getPendingRooms();

        assertEquals(200, response.getStatusCode());
        assertEquals(1, response.getRoomList().size());
        assertEquals(RoomModerationStatus.PENDING, response.getRoomList().get(0).getModerationStatus());
        assertEquals("host@example.com", response.getRoomList().get(0).getOwnerEmail());
    }

    @Test
    void getRooms_InvalidStatus() {
        Response response = adminRoomService.getRooms("WRONG");

        assertEquals(400, response.getStatusCode());
        assertEquals("Invalid status", response.getMessage());
        verify(roomRepository, never()).findForModerationByStatus(any());
    }

    @Test
    void approveRoom_SetsApproved() {
        when(roomRepository.findByIdWithImagesAndOwner(11L)).thenReturn(Optional.of(pendingRoom));
        when(roomRepository.save(any(Room.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Response response = adminRoomService.approveRoom(11L);

        assertEquals(200, response.getStatusCode());
        assertEquals(RoomModerationStatus.APPROVED, response.getRoom().getModerationStatus());
        ArgumentCaptor<Room> captor = ArgumentCaptor.forClass(Room.class);
        verify(roomRepository).save(captor.capture());
        assertEquals(RoomModerationStatus.APPROVED, captor.getValue().getModerationStatus());
    }

    @Test
    void rejectRoom_RequiresNoteAndStoresIt() {
        when(roomRepository.findByIdWithImagesAndOwner(11L)).thenReturn(Optional.of(pendingRoom));
        when(roomRepository.save(any(Room.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Response missing = adminRoomService.rejectRoom(11L, "  ");
        assertEquals(400, missing.getStatusCode());
        assertEquals("Rejection reason is required", missing.getMessage());
        verify(roomRepository, never()).save(any(Room.class));

        Response response = adminRoomService.rejectRoom(11L, "  Photos look like stock images  ");

        assertEquals(200, response.getStatusCode());
        assertEquals(RoomModerationStatus.REJECTED, response.getRoom().getModerationStatus());
        assertEquals("Photos look like stock images", response.getRoom().getModerationNote());
        ArgumentCaptor<Room> captor = ArgumentCaptor.forClass(Room.class);
        verify(roomRepository).save(captor.capture());
        assertEquals("Photos look like stock images", captor.getValue().getModerationNote());
    }

    @Test
    void approveRoom_ClearsPreviousRejectionNote() {
        pendingRoom.setModerationStatus(RoomModerationStatus.REJECTED);
        pendingRoom.setModerationNote("Fix the address");
        when(roomRepository.findByIdWithImagesAndOwner(11L)).thenReturn(Optional.of(pendingRoom));
        when(roomRepository.save(any(Room.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Response response = adminRoomService.approveRoom(11L);

        assertEquals(200, response.getStatusCode());
        assertEquals(RoomModerationStatus.APPROVED, response.getRoom().getModerationStatus());
        assertNull(response.getRoom().getModerationNote());
    }

    @Test
    void approveRoom_NotFound() {
        when(roomRepository.findByIdWithImagesAndOwner(11L)).thenReturn(Optional.empty());

        Response response = adminRoomService.approveRoom(11L);

        assertEquals(404, response.getStatusCode());
        assertEquals("Room Not Found", response.getMessage());
        verify(roomRepository, never()).save(any(Room.class));
    }

    @Test
    void deleteRoom_BlockedWhenBookingsExist() {
        when(roomRepository.findByIdWithImagesAndOwner(11L)).thenReturn(Optional.of(pendingRoom));
        when(bookingRepository.existsByRoomIdAndStatusNot(11L, com.armastay.entity.BookingStatus.CANCELLED)).thenReturn(true);

        Response response = adminRoomService.deleteRoom(11L);

        assertEquals(400, response.getStatusCode());
        assertEquals("Cannot delete listing with existing bookings", response.getMessage());
        verify(roomRepository, never()).delete(any(Room.class));
    }

    @Test
    void deleteRoom_RemovesCloudinaryAndRow() {
        when(roomRepository.findByIdWithImagesAndOwner(11L)).thenReturn(Optional.of(pendingRoom));
        when(bookingRepository.existsByRoomIdAndStatusNot(11L, com.armastay.entity.BookingStatus.CANCELLED)).thenReturn(false);

        Response response = adminRoomService.deleteRoom(11L);

        assertEquals(200, response.getStatusCode());
        verify(cloudinaryService).deleteImage("pid-1");
        verify(roomRepository).delete(pendingRoom);
    }

    @Test
    void getCalendar_ReturnsOccupancyForAnyListing() {
        when(roomRepository.findByIdWithImagesAndOwner(11L)).thenReturn(Optional.of(pendingRoom));
        Booking confirmed = new Booking();
        confirmed.setCheckInDate(LocalDate.of(2026, 9, 10));
        confirmed.setCheckOutDate(LocalDate.of(2026, 9, 12));
        confirmed.setStatus(BookingStatus.CONFIRMED);
        confirmed.setCreatedAt(Instant.now());
        when(bookingRepository.findByRoomId(11L)).thenReturn(List.of(confirmed));
        when(stayBlockRepository.findByRoomIdOrderByStartDateAsc(11L)).thenReturn(List.of());

        Response response = adminRoomService.getCalendar(11L, 2026, 9);

        assertEquals(200, response.getStatusCode());
        ListingCalendarDTO calendar = (ListingCalendarDTO) response.getData();
        assertEquals(11L, calendar.getRoomId());
        assertEquals(List.of("2026-09-10", "2026-09-11"), calendar.getOccupiedDates());
        assertEquals(2, calendar.getOccupiedNightCount());
        assertEquals(30, calendar.getNightsInMonth());
        assertEquals(6.7, calendar.getOccupancyPercent());
    }

    @Test
    void getCalendar_NotFound() {
        when(roomRepository.findByIdWithImagesAndOwner(99L)).thenReturn(Optional.empty());

        Response response = adminRoomService.getCalendar(99L, 2026, 9);

        assertEquals(404, response.getStatusCode());
        assertEquals("Room Not Found", response.getMessage());
    }
}
