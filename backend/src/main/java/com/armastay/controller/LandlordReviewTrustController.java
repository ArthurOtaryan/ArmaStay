package com.armastay.controller;

import com.armastay.dto.Response;
import com.armastay.security.AuthenticatedUserResolver;
import com.armastay.service.interfaces.IReviewTrustService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** The host's side of review trust: the wave notice and disputes. Ownership is checked in the service. */
@RestController
@RequestMapping("/landlord/rooms")
@PreAuthorize("hasAuthority('LANDLORD')")
public class LandlordReviewTrustController {

    private final IReviewTrustService reviewTrustService;
    private final AuthenticatedUserResolver authenticatedUserResolver;

    public LandlordReviewTrustController(IReviewTrustService reviewTrustService, AuthenticatedUserResolver authenticatedUserResolver) {
        this.reviewTrustService = reviewTrustService;
        this.authenticatedUserResolver = authenticatedUserResolver;
    }

    @GetMapping("/{roomId}/review-disputes")
    public ResponseEntity<Response> view(@PathVariable Long roomId, @RequestParam(required = false) String lang) {
        return reply(reviewTrustService.hostView(authenticatedUserResolver.requireCurrentUser(), roomId, lang));
    }

    /** Body: {"text": "..."} (1-500 characters). */
    @PostMapping("/{roomId}/review-disputes/{reviewId}")
    public ResponseEntity<Response> dispute(@PathVariable Long roomId, @PathVariable Long reviewId, @RequestBody Map<String, String> body) {
        return reply(reviewTrustService.dispute(authenticatedUserResolver.requireCurrentUser(), roomId, reviewId, body.get("text")));
    }

    private static ResponseEntity<Response> reply(Response response) {
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }
}
