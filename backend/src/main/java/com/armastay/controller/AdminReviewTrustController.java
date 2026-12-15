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

/** Admin: open waves and disputes, weights and flags of one listing's reviews, decisions with a reason. */
@RestController
@RequestMapping("/admin/review-trust")
@PreAuthorize("hasAuthority('ADMIN')")
public class AdminReviewTrustController {

    public record Decision(Boolean counts, String reason) {
    }

    public record CloseBurst(String note) {
    }

    private final IReviewTrustService reviewTrustService;
    private final AuthenticatedUserResolver authenticatedUserResolver;

    public AdminReviewTrustController(IReviewTrustService reviewTrustService, AuthenticatedUserResolver authenticatedUserResolver) {
        this.reviewTrustService = reviewTrustService;
        this.authenticatedUserResolver = authenticatedUserResolver;
    }

    @GetMapping
    public ResponseEntity<Response> queue(@RequestParam(required = false) String lang) {
        return reply(reviewTrustService.adminQueue(lang));
    }

    @GetMapping("/rooms/{roomId}")
    public ResponseEntity<Response> room(@PathVariable Long roomId) {
        return reply(reviewTrustService.adminRoom(roomId));
    }

    /** Body: {"counts": true|false, "reason": "..."}; also closes the host's dispute of this review. */
    @PostMapping("/reviews/{reviewId}/decision")
    public ResponseEntity<Response> decide(@PathVariable Long reviewId, @RequestBody Decision decision) {
        return reply(reviewTrustService.decide(authenticatedUserResolver.requireCurrentUser(), reviewId, decision.counts(), decision.reason()));
    }

    /** Body: {"note": "..."} (optional). */
    @PostMapping("/rooms/{roomId}/burst/close")
    public ResponseEntity<Response> closeBurst(@PathVariable Long roomId, @RequestBody CloseBurst body) {
        return reply(reviewTrustService.closeBurst(authenticatedUserResolver.requireCurrentUser(), roomId, body.note()));
    }

    private static ResponseEntity<Response> reply(Response response) {
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }
}
