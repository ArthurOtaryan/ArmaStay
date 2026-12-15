package com.armastay.controller;

import com.armastay.dto.HotelDTO;
import com.armastay.dto.Response;
import com.armastay.service.interfaces.IHotelService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/hotels")
@PreAuthorize("hasAuthority('ADMIN')")
public class AdminHotelController {

    private final IHotelService hotelService;

    public AdminHotelController(IHotelService hotelService) {
        this.hotelService = hotelService;
    }

    @GetMapping
    public ResponseEntity<Response> listHotels() {
        Response response = hotelService.listHotels();
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @PostMapping
    public ResponseEntity<Response> createHotel(@RequestBody HotelDTO request) {
        Response response = hotelService.createHotel(request);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @GetMapping("/{hotelId}")
    public ResponseEntity<Response> getHotel(@PathVariable Long hotelId) {
        Response response = hotelService.getHotel(hotelId);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }
}
