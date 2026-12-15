package com.armastay.controller;

import com.armastay.dto.RejectRoomRequest;
import com.armastay.dto.Response;
import com.armastay.service.interfaces.IAdminRoomService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/rooms")
@PreAuthorize("hasAuthority('ADMIN')")
public class AdminRoomController {

    @Autowired
    private IAdminRoomService adminRoomService;

    @GetMapping("/pending")
    public ResponseEntity<Response> getPendingRooms() {
        Response response = adminRoomService.getPendingRooms();
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @GetMapping
    public ResponseEntity<Response> getRooms(@RequestParam(value = "status", required = false) String status) {
        Response response = adminRoomService.getRooms(status);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @GetMapping("/{roomId:\\d+}")
    public ResponseEntity<Response> getRoom(@PathVariable Long roomId) {
        Response response = adminRoomService.getRoom(roomId);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @GetMapping("/{roomId:\\d+}/calendar")
    public ResponseEntity<Response> getCalendar(
            @PathVariable Long roomId,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month
    ) {
        Response response = adminRoomService.getCalendar(roomId, year, month);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @PutMapping("/{roomId}/approve")
    public ResponseEntity<Response> approveRoom(@PathVariable Long roomId) {
        Response response = adminRoomService.approveRoom(roomId);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @PutMapping("/{roomId}/reject")
    public ResponseEntity<Response> rejectRoom(
            @PathVariable Long roomId,
            @RequestBody(required = false) RejectRoomRequest request
    ) {
        String note = request == null ? null : request.getModerationNote();
        Response response = adminRoomService.rejectRoom(roomId, note);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @DeleteMapping("/{roomId}")
    public ResponseEntity<Response> deleteRoom(@PathVariable Long roomId) {
        Response response = adminRoomService.deleteRoom(roomId);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }
}
