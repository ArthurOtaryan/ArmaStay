package com.armastay.controller;

import com.armastay.dto.Response;
import com.armastay.entity.Room;
import com.armastay.repository.RoomRepository;
import com.armastay.reviews.ReviewSummaryService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/reviews/summaries")
@PreAuthorize("hasAuthority('ADMIN')")
public class AdminReviewSummaryController {

    private final ReviewSummaryService reviewSummaryService;
    private final RoomRepository roomRepository;

    public AdminReviewSummaryController(ReviewSummaryService reviewSummaryService, RoomRepository roomRepository) {
        this.reviewSummaryService = reviewSummaryService;
        this.roomRepository = roomRepository;
    }

    /**
     * Builds missing summaries for existing reviews (e.g. after the demo seed).
     * delayMs spaces model calls for free provider tiers.
     */
    @PostMapping("/backfill")
    public ResponseEntity<Response> backfill(@RequestParam(defaultValue = "0") long delayMs) {
        Response response = new Response();
        response.setStatusCode(200);
        response.setMessage("successful");
        response.setData(reviewSummaryService.backfill(
                roomRepository.findAll().stream().map(Room::getId).sorted().toList(), Math.max(0, Math.min(delayMs, 60_000))));
        return ResponseEntity.ok(response);
    }
}
