package com.armastay.controller;

import com.armastay.config.seed.DemoResetService;
import com.armastay.dto.Response;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** "Prepare the demo" (PRD-5). Exists only in the dev profile, so production has no such endpoint. */
@RestController
@Profile("dev & !prod")
@ConditionalOnProperty(name = "demo.reset.enabled", havingValue = "true")
@RequestMapping("/admin/demo")
@PreAuthorize("hasAuthority('ADMIN')")
public class AdminDemoController {

    private final DemoResetService demoResetService;

    public AdminDemoController(DemoResetService demoResetService) {
        this.demoResetService = demoResetService;
    }

    /** Body: {"database": "..."}, the exact name shown by the preview. */
    public record Confirmation(String database) {
    }

    /** Which database, and how many rows of each kind the reset would remove. Changes nothing. */
    @GetMapping("/preview")
    public ResponseEntity<Response> preview() {
        try {
            return reply(200, "successful", demoResetService.preview());
        } catch (IllegalStateException refused) {
            return reply(409, refused.getMessage(), null);
        }
    }

    /** Lets the admin page decide whether to show the button. */
    @GetMapping
    public ResponseEntity<Response> available() {
        return reply(200, "successful", Map.of("resetAvailable", true));
    }

    @PostMapping("/reset")
    public ResponseEntity<Response> reset(@RequestBody(required = false) Confirmation confirmation) {
        try {
            return reply(200, "successful", demoResetService.reset(confirmation == null ? null : confirmation.database()));
        } catch (IllegalArgumentException notConfirmed) {
            return reply(400, notConfirmed.getMessage(), null);
        } catch (IllegalStateException refused) {
            return reply(409, refused.getMessage(), null);
        }
    }

    private static ResponseEntity<Response> reply(int status, String message, Object data) {
        Response response = new Response();
        response.setStatusCode(status);
        response.setMessage(message);
        response.setData(data);
        return ResponseEntity.status(status).body(response);
    }
}
