package com.armastay.controller;

import com.armastay.dto.Response;
import com.armastay.pricing.PriceSuggestionService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/pricing")
@PreAuthorize("hasAuthority('ADMIN')")
public class AdminPricingController {

    private final PriceSuggestionService priceSuggestionService;

    public AdminPricingController(PriceSuggestionService priceSuggestionService) {
        this.priceSuggestionService = priceSuggestionService;
    }

    /** Recomputes host price suggestions now (after approving an event, for example). */
    @PostMapping("/run")
    public ResponseEntity<Response> run() {
        Response response = new Response();
        response.setStatusCode(200);
        response.setMessage("successful");
        response.setData(priceSuggestionService.run());
        return ResponseEntity.ok(response);
    }
}
