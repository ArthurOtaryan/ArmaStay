package com.armastay.controller;

import com.armastay.dto.Response;
import com.armastay.events.EventProtectionService;
import com.armastay.security.AuthenticatedUserResolver;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** The signed-in guest's event protection cases and their choice (refund / keep). Ownership is checked in the service. */
@RestController
@RequestMapping("/protection-cases")
public class EventProtectionController {

    private final EventProtectionService protectionService;
    private final AuthenticatedUserResolver authenticatedUserResolver;

    public EventProtectionController(EventProtectionService protectionService, AuthenticatedUserResolver authenticatedUserResolver) {
        this.protectionService = protectionService;
        this.authenticatedUserResolver = authenticatedUserResolver;
    }

    @GetMapping("/mine")
    public ResponseEntity<Response> mine() {
        Response response = protectionService.myCases(authenticatedUserResolver.requireCurrentUser());
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    /** Body: {"choice": "REFUND" | "KEEP"}. */
    @PostMapping("/{caseId}/choose")
    public ResponseEntity<Response> choose(@PathVariable Long caseId, @RequestBody Map<String, String> body) {
        Response response = protectionService.choose(authenticatedUserResolver.requireCurrentUser(), caseId,
                body == null ? null : body.get("choice"));
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }
}
