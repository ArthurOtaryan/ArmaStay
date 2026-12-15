package com.armastay.controller;

import com.armastay.dto.Response;
import com.armastay.pricing.PriceFairnessService;
import com.armastay.service.interfaces.IPriceFairnessService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Public price traffic light: is the price for these dates the usual one, why, and how to pay less. */
@RestController
@RequestMapping("/rooms")
public class PriceFairnessController {

    private final IPriceFairnessService priceFairnessService;

    public PriceFairnessController(IPriceFairnessService priceFairnessService) {
        this.priceFairnessService = priceFairnessService;
    }

    @GetMapping("/{roomId}/price-fairness")
    public ResponseEntity<Response> getPriceFairness(@PathVariable Long roomId,
                                                     @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn,
                                                     @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut,
                                                     @RequestParam(required = false) Integer adults,
                                                     @RequestParam(required = false) String lang) {
        if (!priceFairnessService.isEnabled()) {
            return ResponseEntity.noContent().build();
        }
        try {
            Optional<PriceFairnessService.PriceFairness> result = priceFairnessService.evaluate(roomId, checkIn, checkOut, adults, lang);
            return result.map(fairness -> reply(200, "successful", fairness))
                    .orElseGet(() -> reply(404, "Room not found", null));
        } catch (IllegalArgumentException exception) {
            return reply(400, exception.getMessage(), null);
        }
    }

    /** Body: {"checkIn": "2026-12-10", "checkOut": "2026-12-12", "adults": 2, "roomIds": [1, 2, 3]} (at most 30 ids). */
    @PostMapping("/price-fairness/batch")
    public ResponseEntity<Response> batch(@RequestBody BatchRequest request) {
        if (!priceFairnessService.isEnabled()) {
            return ResponseEntity.noContent().build();
        }
        try {
            Map<Long, PriceFairnessService.Light> lights = priceFairnessService.batch(
                    request.roomIds(), request.checkIn(), request.checkOut(), request.adults());
            return reply(200, "successful", List.copyOf(lights.values()));
        } catch (IllegalArgumentException exception) {
            return reply(400, exception.getMessage(), null);
        }
    }

    public record BatchRequest(LocalDate checkIn, LocalDate checkOut, Integer adults, List<Long> roomIds) {
    }

    private static ResponseEntity<Response> reply(int status, String message, Object data) {
        Response response = new Response();
        response.setStatusCode(status);
        response.setMessage(message);
        response.setData(data);
        return ResponseEntity.status(status).body(response);
    }
}
