package com.armastay.controller;

import com.armastay.dto.Response;
import com.armastay.dto.RoomSearchCriteria;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;
import com.armastay.service.interfaces.IRoomService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RoomControllerTest {

    @Mock
    private IRoomService roomService;

    @InjectMocks
    private RoomController roomController;

    private Room testRoom;
    private Response successResponse;
    private Response errorResponse;
    private MultipartFile testPhoto;

    @BeforeEach
    void setUp() {
        // Create test room
        testRoom = new Room();
        testRoom.setId(1L);
        testRoom.setRoomType("Deluxe");
        testRoom.setRoomPrice(new BigDecimal("200.00"));
        testRoom.setRoomDescription("Spacious room with ocean view");
        testRoom.setAddress("123 Beach Road");
        testRoom.setCity("Miami");
        testRoom.setLatitude(25.7617);
        testRoom.setLongitude(-80.1918);
        testRoom.setMaxAdults(2);
        testRoom.setMaxChildren(1);
        testRoom.setHotelName("Ocean View Hotel");

        // Create test photo
        testPhoto = new MockMultipartFile(
            "photo",
            "test.jpg",
            "image/jpeg",
            "test image content".getBytes()
        );

        // Create test responses
        successResponse = new Response(200, "Success", testRoom);
        errorResponse = new Response(400, "Error", null);
    }

    @Test
    @WithMockUser(authorities = {"ADMIN"})
    void addNewRoom_Success() {
        // Arrange
        when(roomService.addNewRoom(
            any(MultipartFile.class),
            anyString(),
            any(BigDecimal.class),
            anyString(),
            anyString(),
            anyString(),
            anyDouble(),
            anyDouble(),
            anyInt(),
            anyInt(),
            anyString(),
            any(),
            any(),
            any(),
            any()
        )).thenReturn(successResponse);

        // Act
        ResponseEntity<Response> response = roomController.addNewRoom(
            testPhoto,
            "Deluxe",
            new BigDecimal("200.00"),
            "Spacious room with ocean view",
            "123 Beach Road",
            "Miami",
            25.7617,
            -80.1918,
            2,
            1,
            "Ocean View Hotel",
            null,
            2,
            "HOTEL",
            null,
            null,
            null,
            null,
            null
        );

        // Assert
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(successResponse, response.getBody());
        verify(roomService).addNewRoom(
            any(MultipartFile.class),
            eq("Deluxe"),
            eq(new BigDecimal("200.00")),
            eq("Spacious room with ocean view"),
            eq("123 Beach Road"),
            eq("Miami"),
            eq(25.7617),
            eq(-80.1918),
            eq(2),
            eq(1),
            eq("Ocean View Hotel"),
            isNull(),
            eq(2),
            eq("HOTEL"),
            any()
        );
    }

    @Test
    @WithMockUser(authorities = {"ADMIN"})
    void addNewRoom_MissingRequiredFields() {
        // Act
        ResponseEntity<Response> response = roomController.addNewRoom(
            null,
            null,
            null,
            "Spacious room with ocean view",
            "123 Beach Road",
            "Miami",
            25.7617,
            -80.1918,
            2,
            1,
            "Ocean View Hotel",
            null,
            1,
            null,
            null,
            null,
            null,
            null,
            null
        );

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals(400, response.getBody().getStatusCode());
        assertEquals("Please provide values for all required fields(photo, roomType, roomPrice)", 
            response.getBody().getMessage());
    }

    @Test
    void getAllRooms_Success() {
        // Arrange
        Response listResponse = new Response(200, "Success", Collections.singletonList(testRoom));
        when(roomService.getAllRooms(null, null)).thenReturn(listResponse);

        // Act
        ResponseEntity<Response> response = roomController.getAllRooms(null, null);

        // Assert
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(listResponse, response.getBody());
        verify(roomService).getAllRooms(null, null);
    }

    @Test
    void getRoomTypes_Success() {
        // Arrange
        List<String> roomTypes = Arrays.asList("Deluxe", "Standard", "Suite");
        when(roomService.getAllRoomTypes()).thenReturn(roomTypes);

        // Act
        List<String> response = roomController.getRoomTypes();

        // Assert
        assertEquals(roomTypes, response);
        verify(roomService).getAllRoomTypes();
    }

    @Test
    void getRoomById_Success() {
        // Arrange
        when(roomService.getRoomById(anyLong())).thenReturn(successResponse);

        // Act
        ResponseEntity<Response> response = roomController.getRoomById(1L);

        // Assert
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(successResponse, response.getBody());
        verify(roomService).getRoomById(1L);
    }

    @Test
    void getAvailableRooms_Success() {
        // Arrange
        Response listResponse = new Response(200, "Success", Collections.singletonList(testRoom));
        when(roomService.getAllAvailableRooms(any(), any())).thenReturn(listResponse);

        // Act
        ResponseEntity<Response> response = roomController.getAvailableRooms(
            LocalDate.now().plusDays(1),
            LocalDate.now().plusDays(3)
        );

        // Assert
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(listResponse, response.getBody());
        verify(roomService).getAllAvailableRooms(any(LocalDate.class), any(LocalDate.class));
    }

    @Test
    void getAvailableRoomsByDateAndType_Success() {
        // Arrange
        Response listResponse = new Response(200, "Success", Collections.singletonList(testRoom));
        when(roomService.getAvailableRoomsByDataAndType(any(), any(), anyString()))
            .thenReturn(listResponse);

        // Act
        ResponseEntity<Response> response = roomController.getAvailableRoomsByDateAndType(
            LocalDate.now().plusDays(1),
            LocalDate.now().plusDays(3),
            "Deluxe"
        );

        // Assert
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(listResponse, response.getBody());
        verify(roomService).getAvailableRoomsByDataAndType(
            any(LocalDate.class),
            any(LocalDate.class),
            eq("Deluxe")
        );
    }

    @Test
    void getAvailableRoomsByDateAndType_MissingFields() {
        // Act
        ResponseEntity<Response> response = roomController.getAvailableRoomsByDateAndType(
            null,
            null,
            null
        );

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals(400, response.getBody().getStatusCode());
        assertEquals("Please provide values for all fields(checkInDate, roomType,checkOutDate)", 
            response.getBody().getMessage());
        verify(roomService, never()).getAvailableRoomsByDataAndType(any(), any(), any());
    }

    @Test
    @WithMockUser(authorities = {"ADMIN"})
    void updateRoom_Success() {
        // Arrange
        when(roomService.updateRoom(
            anyLong(),
            anyString(),
            anyString(),
            any(BigDecimal.class),
            any(MultipartFile.class),
            anyString(),
            anyString(),
            anyDouble(),
            anyDouble(),
            anyString(),
            any(),
            anyInt(),
            anyInt(),
            any(),
            any(),
            any()
        )).thenReturn(successResponse);

        // Act
        ResponseEntity<Response> response = roomController.updateRoom(
            1L,
            testPhoto,
            "Deluxe",
            new BigDecimal("200.00"),
            "Spacious room with ocean view",
            "123 Beach Road",
            "Miami",
            25.7617,
            -80.1918,
            "Ocean View Hotel",
            null,
            2,
            1,
            2,
            "HOTEL",
            null,
            null,
            null,
            null,
            null
        );

        // Assert
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(successResponse, response.getBody());
        verify(roomService).updateRoom(
            eq(1L),
            eq("Spacious room with ocean view"),
            eq("Deluxe"),
            eq(new BigDecimal("200.00")),
            any(MultipartFile.class),
            eq("123 Beach Road"),
            eq("Miami"),
            eq(25.7617),
            eq(-80.1918),
            eq("Ocean View Hotel"),
            isNull(),
            eq(2),
            eq(1),
            eq(2),
            eq("HOTEL"),
            any()
        );
    }

    @Test
    @WithMockUser(authorities = {"ADMIN"})
    void deleteRoom_Success() {
        // Arrange
        when(roomService.deleteRoom(anyLong())).thenReturn(successResponse);

        // Act
        ResponseEntity<Response> response = roomController.deleteRoom(1L);

        // Assert
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(successResponse, response.getBody());
        verify(roomService).deleteRoom(1L);
    }

    @Test
    void searchRooms_passesHousePropertyKindToService() {
        when(roomService.searchRooms(any(RoomSearchCriteria.class))).thenReturn(successResponse);

        ResponseEntity<Response> response = roomController.searchRooms(
                null, null, null, null, "HOUSE", null, null, null, null, null, null, null, null, null, null, null, false, false, null, null, null, null, null, null);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        ArgumentCaptor<RoomSearchCriteria> captor = ArgumentCaptor.forClass(RoomSearchCriteria.class);
        verify(roomService).searchRooms(captor.capture());
        assertEquals(PropertyKind.HOUSE, captor.getValue().getPropertyKind());
    }

    @Test
    void searchRooms_blankPropertyKindMeansBoth() {
        when(roomService.searchRooms(any(RoomSearchCriteria.class))).thenReturn(successResponse);

        roomController.searchRooms(
                null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, false, false, null, null, null, null, null, null);

        ArgumentCaptor<RoomSearchCriteria> captor = ArgumentCaptor.forClass(RoomSearchCriteria.class);
        verify(roomService).searchRooms(captor.capture());
        assertNull(captor.getValue().getPropertyKind());
    }

    @Test
    void searchRooms_passesAmenityCodesAndRejectsUnknownOnes() {
        when(roomService.searchRooms(any(RoomSearchCriteria.class))).thenReturn(successResponse);

        roomController.searchRooms(
                "Yerevan", null, null, null, null, null, null, null, null, null, null, null, null, null, "wifi,PARKING,WIFI",
                null, false, false, null, null, null, null, null, null);
        ArgumentCaptor<RoomSearchCriteria> captor = ArgumentCaptor.forClass(RoomSearchCriteria.class);
        verify(roomService).searchRooms(captor.capture());
        assertEquals(List.of("WIFI", "PARKING"), captor.getValue().getAmenities());

        ResponseEntity<Response> bad = roomController.searchRooms(
                null, null, null, null, null, null, null, null, null, null, null, null, null, null, "HELIPAD",
                null, false, false, null, null, null, null, null, null);
        assertEquals(HttpStatus.BAD_REQUEST, bad.getStatusCode());
        assertEquals("Unknown amenity: HELIPAD", bad.getBody().getMessage());
    }

    @Test
    void searchRooms_passesTrustFiltersAndRejectsUnknownAspects() {
        when(roomService.searchRooms(any(RoomSearchCriteria.class))).thenReturn(successResponse);

        roomController.searchRooms(
                "Yerevan", null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                "noise,WIFI,NOISE", true, true, null, null, null, null, null, null);
        ArgumentCaptor<RoomSearchCriteria> captor = ArgumentCaptor.forClass(RoomSearchCriteria.class);
        verify(roomService).searchRooms(captor.capture());
        assertEquals(List.of(com.armastay.honesty.HonestyAspect.NOISE, com.armastay.honesty.HonestyAspect.WIFI),
                captor.getValue().getConfirmedAspects());
        assertTrue(captor.getValue().isExcludeContradicted());
        assertTrue(captor.getValue().isFairPriceOnly());

        ResponseEntity<Response> bad = roomController.searchRooms(
                null, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                "POOL", false, false, null, null, null, null, null, null);
        assertEquals(HttpStatus.BAD_REQUEST, bad.getStatusCode());
        assertTrue(bad.getBody().getMessage().startsWith("Unknown aspect: POOL"));
    }

    @Test
    void amenityCatalogIsPublicData() {
        ResponseEntity<Response> response = roomController.getAmenityCatalog();
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertTrue(((java.util.Map<?, ?>) response.getBody().getData()).containsKey("amenities"));
    }

    @Test
    void searchRooms_rejectsUnknownPropertyKind() {
        ResponseEntity<Response> response = roomController.searchRooms(
                null, null, null, null, "villa", null, null, null, null, null, null, null, null, null, null, null, false, false, null, null, null, null, null, null);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals(400, response.getBody().getStatusCode());
        verify(roomService, never()).searchRooms(any());
    }
} 