package com.armastay.controller;

import com.armastay.dto.EventDTO;
import com.armastay.dto.Response;
import com.armastay.events.EventCollectorJob;
import com.armastay.service.interfaces.IEventService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/admin/events")
@PreAuthorize("hasAuthority('ADMIN')")
public class AdminEventController {

    private final IEventService eventService;
    private final EventCollectorJob eventCollectorJob;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.armastay.security.AuthenticatedUserResolver authenticatedUserResolver;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.armastay.events.EventProtectionService eventProtectionService;

    public AdminEventController(IEventService eventService, EventCollectorJob eventCollectorJob) {
        this.eventService = eventService;
        this.eventCollectorJob = eventCollectorJob;
    }

    @GetMapping
    public ResponseEntity<Response> list(@RequestParam(required = false) String status) {
        return reply(eventService.listEvents(status));
    }

    @PostMapping
    public ResponseEntity<Response> create(@RequestBody EventDTO request) {
        return reply(eventService.createEvent(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<Response> update(@PathVariable Long id, @RequestBody EventDTO request) {
        return reply(eventService.updateEvent(id, request));
    }

    @PostMapping("/{id}/approve")
    public ResponseEntity<Response> approve(@PathVariable Long id) {
        return reply(eventService.setStatus(id, "APPROVED"));
    }

    @PostMapping("/{id}/reject")
    public ResponseEntity<Response> reject(@PathVariable Long id) {
        return reply(eventService.setStatus(id, "REJECTED"));
    }

    /** Body: {"reason": "..."} (required). Only for approved or rescheduled events; protected bookings react after the commit. */
    @PostMapping("/{id}/cancel")
    public ResponseEntity<Response> cancel(@PathVariable Long id, @RequestBody java.util.Map<String, String> body) {
        return reply(eventService.cancelEvent(id, currentAdminId(), body == null ? null : body.get("reason")));
    }

    /** Body: {"startsOn": "2026-12-20", "endsOn": "2026-12-21", "reason": "..."} (reason required). */
    @PostMapping("/{id}/reschedule")
    public ResponseEntity<Response> reschedule(@PathVariable Long id, @RequestBody RescheduleRequest body) {
        return reply(eventService.rescheduleEvent(id, currentAdminId(), body.startsOn(), body.endsOn(), body.reason()));
    }

    /** How many upcoming confirmed bookings a cancel or reschedule would touch (shown before the admin confirms). */
    @GetMapping("/{id}/protection-impact")
    public ResponseEntity<Response> protectionImpact(@PathVariable Long id) {
        Response response = new Response();
        response.setStatusCode(200);
        response.setMessage("successful");
        response.setData(eventProtectionService == null ? java.util.Map.of() : eventProtectionService.impact(id));
        return ResponseEntity.ok(response);
    }

    /** Events the collector no longer finds at their source: hints for the admin, nothing changed automatically. */
    @GetMapping("/source-hints")
    public ResponseEntity<Response> sourceHints() {
        return reply(eventService.sourceHints());
    }

    public record RescheduleRequest(java.time.LocalDate startsOn, java.time.LocalDate endsOn, String reason) {
    }

    private Long currentAdminId() {
        return authenticatedUserResolver == null ? null : authenticatedUserResolver.requireCurrentUser().getId();
    }

    /** Body: {"text": "..."} or {"url": "https://..."}. Returns unsaved previews. */
    @PostMapping("/extract")
    public ResponseEntity<Response> extract(@RequestBody Map<String, String> body) {
        return reply(eventService.extractPreview(body.get("text"), body.get("url")));
    }

    /** Saves the previews the admin kept, as PENDING_REVIEW. */
    @PostMapping("/batch")
    public ResponseEntity<Response> saveExtracted(@RequestBody List<EventDTO> events) {
        return reply(eventService.saveExtracted(events));
    }

    /** Runs the collector now, even when the daily schedule is off. */
    @PostMapping("/collect")
    public ResponseEntity<Response> collect() {
        Response response = new Response();
        response.setStatusCode(200);
        response.setMessage("successful");
        response.setData(eventCollectorJob.collect());
        return reply(response);
    }

    private static ResponseEntity<Response> reply(Response response) {
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }
}
