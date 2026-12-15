package com.armastay.controller;

import com.armastay.dto.Response;
import com.armastay.honesty.HonestyBackfill;
import com.armastay.honesty.HonestyPreviewService;
import com.armastay.service.interfaces.IHonestyService;
import com.armastay.security.AuthenticatedUserResolver;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** Admin: all honesty reports, dismissing false alarms, recomputing existing listings, checking pasted text. */
@RestController
@RequestMapping("/admin/honesty")
@PreAuthorize("hasAuthority('ADMIN')")
public class AdminHonestyController {

    private final IHonestyService reportService;
    private final HonestyPreviewService previewService;
    private final HonestyBackfill backfill;
    private final AuthenticatedUserResolver authenticatedUserResolver;

    public AdminHonestyController(IHonestyService reportService, HonestyPreviewService previewService,
                                  HonestyBackfill backfill, AuthenticatedUserResolver authenticatedUserResolver) {
        this.reportService = reportService;
        this.previewService = previewService;
        this.backfill = backfill;
        this.authenticatedUserResolver = authenticatedUserResolver;
    }

    @GetMapping
    public ResponseEntity<Response> list(@RequestParam(required = false) String status, @RequestParam(required = false) String lang) {
        return reply(reportService.adminList(status, lang));
    }

    /** Body: {"reason": "..."} (required). */
    @PostMapping("/{roomId}/{aspect}/dismiss")
    public ResponseEntity<Response> dismiss(@PathVariable Long roomId, @PathVariable String aspect, @RequestBody Map<String, String> body) {
        return reply(reportService.dismiss(authenticatedUserResolver.requireCurrentUser().getId(), roomId, aspect, body.get("reason")));
    }

    /** Moderation: hide the host's public reply to this flag. */
    @DeleteMapping("/{roomId}/{aspect}/reply")
    public ResponseEntity<Response> removeReply(@PathVariable Long roomId, @PathVariable String aspect) {
        return reply(reportService.removeReply(authenticatedUserResolver.requireCurrentUser().getId(), roomId, aspect));
    }

    /** Starts the recompute of every approved listing in the background; 409 when one is already running. */
    @PostMapping("/backfill")
    public ResponseEntity<Response> startBackfill(@RequestParam(defaultValue = "0") long delayMs) {
        Response response = new Response();
        if (!backfill.tryStart()) {
            response.setStatusCode(409);
            response.setMessage("A backfill is already running");
            response.setData(backfill.status());
            return reply(response);
        }
        backfill.run(Math.max(0, Math.min(delayMs, 60_000)));
        response.setStatusCode(202);
        response.setMessage("started");
        return reply(response);
    }

    @GetMapping("/backfill")
    public ResponseEntity<Response> backfillStatus() {
        Response response = new Response();
        response.setStatusCode(200);
        response.setMessage("successful");
        response.setData(backfill.status());
        return reply(response);
    }

    /** Body: {"description": "...", "reviews": [{"rating": 2, "text": "...", "date": "2026-10-01"}], "lang": "ru"}. Nothing is saved. */
    @PostMapping("/preview")
    public ResponseEntity<Response> preview(@RequestBody PreviewRequest request) {
        return reply(previewService.preview(request.description(), request.reviews(), request.lang()));
    }

    public record PreviewRequest(String description, List<HonestyPreviewService.PreviewReview> reviews, String lang) {
    }

    private static ResponseEntity<Response> reply(Response response) {
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }
}
