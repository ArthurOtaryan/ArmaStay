package com.armastay.controller;

import com.armastay.dto.Response;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.events.EventBookingLink;
import com.armastay.repository.RoomRepository;
import com.armastay.service.implementations.EventService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/** Public: events a stay can be linked to ("I travel for this event", EVP-2). */
@RestController
public class EventLinkController {

    private final EventBookingLink eventBookingLink;
    private final RoomRepository roomRepository;

    public EventLinkController(EventBookingLink eventBookingLink, RoomRepository roomRepository) {
        this.eventBookingLink = eventBookingLink;
        this.roomRepository = roomRepository;
    }

    @GetMapping("/rooms/{roomId}/linkable-events")
    @Transactional(readOnly = true)
    public ResponseEntity<Response> linkableEvents(@PathVariable Long roomId,
                                                   @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn,
                                                   @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut) {
        Response response = new Response();
        return roomRepository.findById(roomId)
                .filter(room -> room.getModerationStatus() == RoomModerationStatus.APPROVED)
                .map(room -> {
                    response.setStatusCode(200);
                    response.setMessage("successful");
                    response.setEventList(eventBookingLink.candidates(room, checkIn, checkOut).stream().map(EventService::toDto).toList());
                    response.setData(java.util.Map.of("eventProtection", room.isEventProtection()));
                    return ResponseEntity.ok(response);
                })
                .orElseGet(() -> {
                    response.setStatusCode(404);
                    response.setMessage("Room not found");
                    return ResponseEntity.status(404).body(response);
                });
    }
}
