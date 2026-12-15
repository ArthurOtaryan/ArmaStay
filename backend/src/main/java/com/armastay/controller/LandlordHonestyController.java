package com.armastay.controller;

import com.armastay.dto.Response;
import com.armastay.service.interfaces.IHonestyService;
import com.armastay.security.AuthenticatedUserResolver;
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

/** The host's own honesty report (drafts included) and public replies to flags. Ownership is checked in the service. */
@RestController
@RequestMapping("/landlord/rooms")
@PreAuthorize("hasAuthority('LANDLORD')")
public class LandlordHonestyController {

    private final IHonestyService reportService;
    private final AuthenticatedUserResolver authenticatedUserResolver;

    public LandlordHonestyController(IHonestyService reportService, AuthenticatedUserResolver authenticatedUserResolver) {
        this.reportService = reportService;
        this.authenticatedUserResolver = authenticatedUserResolver;
    }

    @GetMapping("/{roomId}/honesty")
    public ResponseEntity<Response> getReport(@PathVariable Long roomId, @RequestParam(required = false) String lang) {
        return reply(reportService.hostView(authenticatedUserResolver.requireCurrentUser(), roomId, lang));
    }

    /** Body: {"text": "..."} (≤ 300 characters, no links). */
    @PostMapping("/{roomId}/honesty/{aspect}/reply")
    public ResponseEntity<Response> replyToFlag(@PathVariable Long roomId, @PathVariable String aspect,
                                                @RequestBody Map<String, String> body) {
        return reply(reportService.hostReply(authenticatedUserResolver.requireCurrentUser(), roomId, aspect, body.get("text")));
    }

    private static ResponseEntity<Response> reply(Response response) {
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }
}
