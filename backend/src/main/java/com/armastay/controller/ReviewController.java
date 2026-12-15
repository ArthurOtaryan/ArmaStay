package com.armastay.controller;

import com.armastay.dto.Response;
import com.armastay.entity.User;
import com.armastay.exception.OurException;
import com.armastay.security.AuthenticatedUserResolver;
import com.armastay.security.UserRoles;
import com.armastay.service.interfaces.IReviewService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/reviews")
public class ReviewController {

    @Autowired
    private IReviewService reviewService;
    @Autowired
    private AuthenticatedUserResolver authenticatedUserResolver;

    @PostMapping("/add")
    @PreAuthorize("hasAuthority('USER')")
    public ResponseEntity<Response> addReview(
            @RequestParam(required = false) Long userId,
            @RequestParam Long roomId,
            @RequestParam Integer rating,
            @RequestParam String comment) {
        try {
            User currentUser = authenticatedUserResolver.requireCurrentUser();
            Response response = reviewService.addReview(currentUser.getId(), roomId, rating, comment);
            return ResponseEntity.status(response.getStatusCode()).body(response);
        } catch (OurException e) {
            return unauthorized(e);
        }
    }

    @GetMapping("/room/{roomId}")
    public ResponseEntity<Response> getRoomReviews(@PathVariable Long roomId) {
        Response response = reviewService.getRoomReviews(roomId);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @GetMapping("/user/{userId}")
    @PreAuthorize("hasAuthority('USER')")
    public ResponseEntity<Response> getUserReviews(@PathVariable Long userId) {
        try {
            User currentUser = authenticatedUserResolver.requireCurrentUser();
            if (!UserRoles.isSelfOrAdmin(currentUser.getId(), userId)) {
                Response response = new Response();
                response.setStatusCode(403);
                response.setMessage("You can only view your own reviews");
                return ResponseEntity.status(403).body(response);
            }
            Response response = reviewService.getUserReviews(userId);
            return ResponseEntity.status(response.getStatusCode()).body(response);
        } catch (OurException e) {
            return unauthorized(e);
        }
    }

    @DeleteMapping("/{reviewId}")
    @PreAuthorize("hasAuthority('USER')")
    public ResponseEntity<Response> deleteReview(@PathVariable Long reviewId) {
        try {
            User currentUser = authenticatedUserResolver.requireCurrentUser();
            Response response = reviewService.deleteReview(reviewId, currentUser.getId());
            return ResponseEntity.status(response.getStatusCode()).body(response);
        } catch (OurException e) {
            return unauthorized(e);
        }
    }

    @PutMapping("/{reviewId}")
    @PreAuthorize("hasAuthority('USER')")
    public ResponseEntity<Response> updateReview(
            @PathVariable Long reviewId,
            @RequestParam Integer rating,
            @RequestParam String comment) {
        try {
            User currentUser = authenticatedUserResolver.requireCurrentUser();
            Response response = reviewService.updateReview(reviewId, currentUser.getId(), rating, comment);
            return ResponseEntity.status(response.getStatusCode()).body(response);
        } catch (OurException e) {
            return unauthorized(e);
        }
    }

    private static ResponseEntity<Response> unauthorized(OurException e) {
        Response response = new Response();
        response.setStatusCode(401);
        response.setMessage(e.getMessage());
        return ResponseEntity.status(401).body(response);
    }
}
