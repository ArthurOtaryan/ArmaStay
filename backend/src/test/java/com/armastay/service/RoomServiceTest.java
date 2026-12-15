package com.armastay.service;

import com.armastay.dto.Response;
import com.armastay.dto.RoomDTO;
import com.armastay.dto.RoomSearchCriteria;
import com.armastay.dto.StayRuleFields;
import com.armastay.entity.Booking;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.Room;
import com.armastay.entity.User;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.exception.OurException;
import com.armastay.repository.BookingRepository;
import com.armastay.repository.ReviewRepository;
import com.armastay.repository.RoomRatingAggregate;
import com.armastay.repository.RoomRepository;
import com.armastay.service.implementations.RoomService;
import com.armastay.service.CloudinaryService;
import com.armastay.service.search.RoomSearchValidator;
import com.armastay.utils.Utils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RoomServiceTest {

    @Mock
    private RoomRepository roomRepository;

    @Mock
    private BookingRepository bookingRepository;

    @Mock
    private CloudinaryService cloudinaryService;

    @Mock
    private RoomSearchValidator roomSearchValidator;

    @Mock
    private ReviewRepository reviewRepository;

    @Mock
    private com.armastay.service.implementations.HotelService hotelService;

    @Mock
    private com.armastay.service.interfaces.IAdminRoomService adminRoomService;

    @Mock
    private org.springframework.context.ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private RoomService roomService;

    private Room testRoom;
    private MultipartFile testPhoto;

    @BeforeEach
    void setUp() {
        testRoom = new Room();
        testRoom.setId(1L);
        testRoom.setRoomType("Standard");
        testRoom.setRoomPrice(new BigDecimal("100.00"));
        testRoom.setRoomDescription("Test room description");
        testRoom.setAddress("Test Address");
        testRoom.setCity("Test City");
        testRoom.setLatitude(40.0);
        testRoom.setLongitude(44.0);
        testRoom.setMaxAdults(2);
        testRoom.setMaxChildren(1);
        testRoom.setMaxCapacity(3);
        testRoom.setHotelName("Test Hotel");
        testRoom.setRoomPhotoUrl("test-photo-url");
    }

    @Test
    void testAddNewRoom_Success() {
        // Arrange
        testPhoto = mock(MultipartFile.class);
        when(testPhoto.isEmpty()).thenReturn(false);
        try {
            when(testPhoto.getBytes()).thenReturn(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00});
        } catch (java.io.IOException impossible) {
            throw new IllegalStateException(impossible);
        }
        when(cloudinaryService.uploadImage(any(MultipartFile.class))).thenReturn("test-photo-url");
        when(roomRepository.save(any(Room.class))).thenReturn(testRoom);

        // Act
        Response response = roomService.addNewRoom(
            testPhoto, "Standard", new BigDecimal("100.00"), "Test description",
            "Test Address", "Test City", 40.0, 44.0, 2, 1, "Test Hotel", null, 2, "HOTEL", StayRuleFields.none()
        );

        // Assert
        assertNotNull(response);
        assertEquals(200, response.getStatusCode());
        assertEquals("successful", response.getMessage());
        assertNotNull(response.getRoom());
        assertEquals(testRoom.getRoomType(), response.getRoom().getRoomType());
        
        verify(cloudinaryService).uploadImage(testPhoto);
        ArgumentCaptor<Room> roomCaptor = ArgumentCaptor.forClass(Room.class);
        verify(roomRepository).save(roomCaptor.capture());
        Room saved = roomCaptor.getValue();
        assertEquals(RoomModerationStatus.APPROVED, saved.getModerationStatus());
        assertEquals("test-photo-url", saved.getRoomPhotoUrl());
        assertEquals(1, saved.getImages().size());
        assertTrue(saved.getImages().get(0).isPrimary());
        assertNull(saved.getOwner());
    }

    @Test
    void testAddNewRoom_UploadImageError() {
        // Arrange
        testPhoto = mock(MultipartFile.class);
        when(testPhoto.isEmpty()).thenReturn(false);
        try {
            when(testPhoto.getBytes()).thenReturn(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00});
        } catch (java.io.IOException impossible) {
            throw new IllegalStateException(impossible);
        }
        when(cloudinaryService.uploadImage(any(MultipartFile.class)))
            .thenThrow(new RuntimeException("Upload failed"));

        // Act
        Response response = roomService.addNewRoom(
            testPhoto, "Standard", new BigDecimal("100.00"), "Test description",
            "Test Address", "Test City", 40.0, 44.0, 2, 1, "Test Hotel", null, 2, "HOTEL", StayRuleFields.none()
        );

        // Assert
        assertNotNull(response);
        assertEquals(500, response.getStatusCode());
        assertTrue(response.getMessage().contains("Error saving a room"));
        
        verify(cloudinaryService).uploadImage(testPhoto);
        verify(roomRepository, never()).save(any(Room.class));
    }

    @Test
    void testGetAllRoomTypes() {
        // Arrange
        List<String> roomTypes = Arrays.asList("Standard", "Deluxe", "Suite");
        when(roomRepository.findDistinctRoomTypes()).thenReturn(roomTypes);

        // Act
        List<String> result = roomService.getAllRoomTypes();

        // Assert
        assertNotNull(result);
        assertEquals(3, result.size());
        assertEquals(roomTypes, result);
        
        verify(roomRepository).findDistinctRoomTypes();
    }

    @Test
    void testGetAllRooms_Success() {
        // Arrange
        List<Room> roomList = Arrays.asList(testRoom);
        when(roomRepository.findByModerationStatusWithCatalog(eq(RoomModerationStatus.APPROVED), any(Pageable.class)))
            .thenReturn(new PageImpl<>(roomList));

        // Act
        Response response = roomService.getAllRooms();

        // Assert
        assertNotNull(response);
        assertEquals(200, response.getStatusCode());
        assertEquals("successful", response.getMessage());
        assertNotNull(response.getRoomList());
        assertEquals(1, response.getRoomList().size());
        
        verify(roomRepository).findByModerationStatusWithCatalog(eq(RoomModerationStatus.APPROVED), any(Pageable.class));
    }

    @Test
    void testDeleteRoom_UsesBookingSafeAdminDelete() {
        Response refused = new Response(400, "Cannot delete listing with existing bookings");
        when(adminRoomService.deleteRoom(1L)).thenReturn(refused);

        Response response = roomService.deleteRoom(1L);

        assertSame(refused, response);
        verify(adminRoomService).deleteRoom(1L);
        verify(roomRepository, never()).deleteById(anyLong());
        verify(roomRepository, never()).delete(any(Room.class));
    }

    @Test
    void testUpdateRoom_Success() {
        // Arrange
        testPhoto = mock(MultipartFile.class);
        when(testPhoto.isEmpty()).thenReturn(false);
        try {
            when(testPhoto.getBytes()).thenReturn(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00});
        } catch (java.io.IOException impossible) {
            throw new IllegalStateException(impossible);
        }
        when(roomRepository.findById(anyLong())).thenReturn(Optional.of(testRoom));
        when(roomRepository.save(any(Room.class))).thenReturn(testRoom);

        // Act
        Response response = roomService.updateRoom(
            1L, "Updated description", "Deluxe", new BigDecimal("150.00"),
            testPhoto, "Updated Address", "Updated City", 41.0, 45.0,
            "Updated Hotel", null, 3, 2, 3, "HOTEL", StayRuleFields.none()
        );

        // Assert
        assertNotNull(response);
        assertEquals(200, response.getStatusCode());
        assertEquals("successful", response.getMessage());
        assertNotNull(response.getRoom());
        
        verify(roomRepository).findById(1L);
        verify(roomRepository).save(any(Room.class));
    }

    @Test
    void adminDescriptionEditOfAnApprovedListingRecomputesHonestyOnlyWhenTheTextChanged() {
        testRoom.setRoomDescription("Quiet street");
        testRoom.setModerationStatus(com.armastay.entity.RoomModerationStatus.APPROVED);
        when(roomRepository.findById(anyLong())).thenReturn(Optional.of(testRoom));
        when(roomRepository.save(any(Room.class))).thenReturn(testRoom);

        roomService.updateRoom(1L, "Quiet street", null, null, null, null, null, null, null, null, null,
                null, null, null, null, StayRuleFields.none());
        verify(eventPublisher, never()).publishEvent(any(Object.class));

        roomService.updateRoom(1L, "Lively street, a bar downstairs", null, null, null, null, null, null, null, null, null,
                null, null, null, null, StayRuleFields.none());
        verify(eventPublisher).publishEvent(new com.armastay.honesty.ListingDescriptionChangedEvent(testRoom.getId()));
    }

    @Test
    void testGetRoomById_Success() {
        // Arrange
        when(roomRepository.findById(anyLong())).thenReturn(Optional.of(testRoom));

        // Act
        Response response = roomService.getRoomById(1L);

        // Assert
        assertNotNull(response);
        assertEquals(200, response.getStatusCode());
        assertEquals("successful", response.getMessage());
        assertNotNull(response.getRoom());
        
        verify(roomRepository).findById(1L);
        verify(bookingRepository).findDateOverlaps(eq(1L), any(), any());
    }

    @Test
    void getRoomById_HidesConfirmationCodesAndOwnerEmail() {
        User owner = new User();
        owner.setId(8L);
        owner.setEmail("host-secret@example.com");
        owner.setFirstName("Host");
        owner.setLastName("Owner");
        Booking occupied = new Booking();
        occupied.setId(44L);
        occupied.setBookingConfirmationCode("SECRET-CODE");
        occupied.setStatus(BookingStatus.CONFIRMED);
        occupied.setCheckInDate(LocalDate.now().plusDays(2));
        occupied.setCheckOutDate(LocalDate.now().plusDays(4));
        occupied.setUser(owner);
        testRoom.setOwner(owner);
        Booking past = new Booking();
        past.setId(45L);
        past.setStatus(BookingStatus.CONFIRMED);
        past.setCheckInDate(LocalDate.now().minusDays(9));
        past.setCheckOutDate(LocalDate.now().minusDays(7));
        when(roomRepository.findById(1L)).thenReturn(Optional.of(testRoom));
        // The repository already limits to upcoming stays; the mapper drops anything older anyway.
        when(bookingRepository.findDateOverlaps(eq(1L), any(), any())).thenReturn(List.of(occupied, past));

        Response response = roomService.getRoomById(1L);

        assertEquals(200, response.getStatusCode());
        assertNull(response.getRoom().getOwnerEmail());
        assertEquals(1, response.getRoom().getBookings().size());
        assertNull(response.getRoom().getBookings().get(0).getBookingConfirmationCode());
        assertNull(response.getRoom().getBookings().get(0).getUser());
        assertEquals(occupied.getCheckInDate(), response.getRoom().getBookings().get(0).getCheckInDate());
    }

    @Test
    void testGetRoomById_PendingHiddenFromPublic() {
        testRoom.setModerationStatus(RoomModerationStatus.PENDING);
        when(roomRepository.findById(anyLong())).thenReturn(Optional.of(testRoom));

        Response response = roomService.getRoomById(1L);

        assertEquals(404, response.getStatusCode());
        assertEquals("Room Not Found", response.getMessage());
    }

    @Test
    void testGetAvailableRoomsByDataAndType_Success() {
        // Arrange
        List<Room> availableRooms = Arrays.asList(testRoom);
        when(roomRepository.findAvailableRoomsByDatesAndTypes(
            any(LocalDate.class), any(LocalDate.class), anyString(), any()
        )).thenReturn(availableRooms);

        // Act
        Response response = roomService.getAvailableRoomsByDataAndType(
            LocalDate.now(), LocalDate.now().plusDays(1), "Standard"
        );

        // Assert
        assertNotNull(response);
        assertEquals(200, response.getStatusCode());
        assertEquals("successful", response.getMessage());
        assertNotNull(response.getRoomList());
        assertEquals(1, response.getRoomList().size());
        
        verify(roomRepository).findAvailableRoomsByDatesAndTypes(
            any(LocalDate.class), any(LocalDate.class), anyString(), any()
        );
    }

    @Test
    void testGetAllAvailableRooms_Success() {
        // Arrange
        List<Room> availableRooms = Arrays.asList(testRoom);
        when(roomRepository.findAvailableRoomsByDates(any(LocalDate.class), any(LocalDate.class), any())).thenReturn(availableRooms);

        // Act
        Response response = roomService.getAllAvailableRooms(LocalDate.now().plusDays(1), LocalDate.now().plusDays(3));

        // Assert
        assertNotNull(response);
        assertEquals(200, response.getStatusCode());
        assertEquals("successful", response.getMessage());
        assertNotNull(response.getRoomList());
        assertEquals(1, response.getRoomList().size());
        
        verify(roomRepository).findAvailableRoomsByDates(any(LocalDate.class), any(LocalDate.class), any());
    }

    @Test
    void testGetAllAvailableRooms_InvalidDates() {
        Response response = roomService.getAllAvailableRooms(LocalDate.now().plusDays(3), LocalDate.now().plusDays(1));

        assertEquals(400, response.getStatusCode());
        verify(roomRepository, never()).findAvailableRoomsByDates(any(), any(), any());
    }

    @Test
    void testGetAllCities() {
        List<String> cities = Arrays.asList("Yerevan", "Sevan");
        when(roomRepository.findDistinctCities()).thenReturn(cities);

        List<String> result = roomService.getAllCities();

        assertEquals(cities, result);
        verify(roomRepository).findDistinctCities();
    }

    @Test
    void testSearchRooms_Success() {
        RoomSearchCriteria criteria = new RoomSearchCriteria();
        criteria.setCity("Yerevan");

        when(roomSearchValidator.validateAndNormalize(criteria)).thenReturn(criteria);
        when(roomRepository.searchRooms(criteria)).thenReturn(Arrays.asList(testRoom));
        when(reviewRepository.findRatingAggregatesByRoomIds(anyList())).thenReturn(Arrays.asList(
                createRatingAggregate(1L, 4.5, 2L)
        ));

        Response response = roomService.searchRooms(criteria);

        assertEquals(200, response.getStatusCode());
        assertEquals(1, response.getRoomList().size());
        assertEquals(4.5, response.getRoomList().get(0).getAvgRating());
        assertEquals(2L, response.getRoomList().get(0).getReviewCount());
    }

    @Test
    void testSearchRooms_ValidationError() {
        RoomSearchCriteria criteria = new RoomSearchCriteria();
        when(roomSearchValidator.validateAndNormalize(criteria))
                .thenThrow(new OurException("Invalid city"));

        Response response = roomService.searchRooms(criteria);

        assertEquals(400, response.getStatusCode());
        assertEquals("Invalid city", response.getMessage());
        verify(roomRepository, never()).searchRooms(any());
    }

    @Test
    void testSearchRooms_houseKindDoesNotReturnHotels() {
        Room house = new Room();
        house.setId(2L);
        house.setRoomType("Entire place");
        house.setRoomPrice(new BigDecimal("80.00"));
        house.setCity("Sevan");
        house.setPropertyKind(com.armastay.entity.PropertyKind.HOUSE);
        house.setMaxAdults(2);
        house.setMaxChildren(1);
        house.setApartmentRooms(2);

        RoomSearchCriteria criteria = new RoomSearchCriteria();
        criteria.setPropertyKind(com.armastay.entity.PropertyKind.HOUSE);

        when(roomSearchValidator.validateAndNormalize(criteria)).thenReturn(criteria);
        when(roomRepository.searchRooms(criteria)).thenReturn(List.of(house));
        when(reviewRepository.findRatingAggregatesByRoomIds(anyList())).thenReturn(List.of());

        Response response = roomService.searchRooms(criteria);

        assertEquals(200, response.getStatusCode());
        assertEquals(1, response.getRoomList().size());
        assertEquals(com.armastay.entity.PropertyKind.HOUSE, response.getRoomList().get(0).getPropertyKind());
        assertTrue(response.getRoomList().stream()
                .noneMatch(room -> room.getPropertyKind() == com.armastay.entity.PropertyKind.HOTEL));
        verify(roomRepository).searchRooms(argThat(passed ->
                passed.getPropertyKind() == com.armastay.entity.PropertyKind.HOUSE));
    }

    private RoomRatingAggregate createRatingAggregate(Long roomId, Double avgRating, Long reviewCount) {
        return new RoomRatingAggregate() {
            @Override
            public Long getRoomId() {
                return roomId;
            }

            @Override
            public Double getAvgRating() {
                return avgRating;
            }

            @Override
            public Long getReviewCount() {
                return reviewCount;
            }
        };
    }

    @Test
    void addNewRoom_RejectsNonPositivePriceBeforeUploading() {
        MultipartFile photo = mock(MultipartFile.class);
        when(photo.isEmpty()).thenReturn(false);

        Response response = roomService.addNewRoom(photo, "Standard", new BigDecimal("-5"), "d", "a", "Yerevan",
                null, null, 2, 0, null, null, 1, "HOTEL", null);

        assertEquals(400, response.getStatusCode());
        verify(cloudinaryService, never()).uploadImage(any(MultipartFile.class));
    }

    @Test
    void addNewRoom_RejectsFileThatIsNotAnImage() throws Exception {
        MultipartFile photo = mock(MultipartFile.class);
        when(photo.isEmpty()).thenReturn(false);
        when(photo.getBytes()).thenReturn("<script>".getBytes());

        Response response = roomService.addNewRoom(photo, "Standard", new BigDecimal("50"), "d", "a", "Yerevan",
                null, null, 2, 0, null, null, 1, "HOTEL", null);

        assertEquals(400, response.getStatusCode());
        verify(cloudinaryService, never()).uploadImage(any(MultipartFile.class));
    }
}
