package com.armastay.controller;

import com.armastay.dto.RejectRoomRequest;
import com.armastay.dto.Response;
import com.armastay.service.interfaces.IAdminRoomService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.security.test.context.support.WithMockUser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminRoomControllerTest {

    @Mock
    private IAdminRoomService adminRoomService;

    @InjectMocks
    private AdminRoomController adminRoomController;

    private Response successResponse;

    @BeforeEach
    void setUp() {
        successResponse = new Response(200, "successful");
    }

    @Test
    @WithMockUser(authorities = {"ADMIN"})
    void getPendingRooms() {
        when(adminRoomService.getPendingRooms()).thenReturn(successResponse);

        ResponseEntity<Response> response = adminRoomController.getPendingRooms();

        assertEquals(200, response.getStatusCode().value());
        verify(adminRoomService).getPendingRooms();
    }

    @Test
    @WithMockUser(authorities = {"ADMIN"})
    void approveRoom() {
        when(adminRoomService.approveRoom(11L)).thenReturn(successResponse);

        ResponseEntity<Response> response = adminRoomController.approveRoom(11L);

        assertEquals(200, response.getStatusCode().value());
        verify(adminRoomService).approveRoom(11L);
    }

    @Test
    @WithMockUser(authorities = {"ADMIN"})
    void rejectRoom() {
        RejectRoomRequest request = new RejectRoomRequest();
        request.setModerationNote("Need a real street address");
        when(adminRoomService.rejectRoom(11L, "Need a real street address")).thenReturn(successResponse);

        ResponseEntity<Response> response = adminRoomController.rejectRoom(11L, request);

        assertEquals(200, response.getStatusCode().value());
        verify(adminRoomService).rejectRoom(11L, "Need a real street address");
    }

    @Test
    @WithMockUser(authorities = {"ADMIN"})
    void getCalendar() {
        when(adminRoomService.getCalendar(11L, 2026, 9)).thenReturn(successResponse);

        ResponseEntity<Response> response = adminRoomController.getCalendar(11L, 2026, 9);

        assertEquals(200, response.getStatusCode().value());
        verify(adminRoomService).getCalendar(11L, 2026, 9);
    }
}
