package com.armastay.controller;

import com.armastay.dto.Response;
import com.armastay.service.interfaces.IHonestyService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.Optional;

/** Public: the published part of a listing's honesty report (204 when there is nothing to show). */
@RestController
@RequestMapping("/rooms")
public class HonestyController {

    private final IHonestyService reportService;

    public HonestyController(IHonestyService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/{roomId}/honesty")
    public ResponseEntity<Response> getHonesty(@PathVariable Long roomId, @RequestParam(required = false) String lang) {
        Optional<Map<String, Object>> view = reportService.guestView(roomId, lang);
        if (view.isEmpty()) {
            return ResponseEntity.noContent().build();
        }
        Response response = new Response();
        response.setStatusCode(200);
        response.setMessage("successful");
        response.setData(view.get());
        return ResponseEntity.ok(response);
    }
}
