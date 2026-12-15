package com.armastay.controller;

import com.armastay.dto.Response;
import com.armastay.dto.SendHostThreadMessageRequest;
import com.armastay.service.interfaces.IHostThreadService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/host-threads")
public class HostThreadController {

    private final IHostThreadService hostThreadService;

    public HostThreadController(IHostThreadService hostThreadService) {
        this.hostThreadService = hostThreadService;
    }

    @PostMapping("/rooms/{roomId}")
    @PreAuthorize("hasAuthority('USER')")
    public ResponseEntity<Response> openForRoom(@PathVariable Long roomId) {
        Response response = hostThreadService.openForRoom(currentUserEmail(), roomId);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @GetMapping
    @PreAuthorize("hasAuthority('USER') or hasAuthority('LANDLORD')")
    public ResponseEntity<Response> list() {
        Response response = hostThreadService.list(currentUserEmail());
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @GetMapping("/{threadId}/messages")
    @PreAuthorize("hasAuthority('USER') or hasAuthority('LANDLORD')")
    public ResponseEntity<Response> messages(
            @PathVariable Long threadId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size
    ) {
        Response response = hostThreadService.messages(currentUserEmail(), threadId, page, size);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @PostMapping("/{threadId}/messages")
    @PreAuthorize("hasAuthority('USER') or hasAuthority('LANDLORD')")
    public ResponseEntity<Response> send(
            @PathVariable Long threadId,
            @Valid @RequestBody SendHostThreadMessageRequest request
    ) {
        Response response = hostThreadService.send(currentUserEmail(), threadId, request.getContent());
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    private String currentUserEmail() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication.getName();
    }
}
