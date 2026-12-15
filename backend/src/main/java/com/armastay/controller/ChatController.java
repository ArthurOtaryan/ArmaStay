package com.armastay.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.dto.CreateConversationRequest;
import com.armastay.dto.Response;
import com.armastay.dto.SendChatMessageRequest;
import com.armastay.service.interfaces.IChatService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

@RestController
@RequestMapping("/chat")
public class ChatController {

    @Autowired
    private IChatService chatService;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    @Qualifier("chatReplyExecutor")
    private Executor chatReplyExecutor;

    @PostMapping("/conversations")
    @PreAuthorize("hasAuthority('USER') or hasAuthority('ADMIN')")
    public ResponseEntity<Response> createConversation(@RequestBody(required = false) CreateConversationRequest request) {
        Response response = chatService.createConversation(currentUserEmail(), request);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @GetMapping("/conversations")
    @PreAuthorize("hasAuthority('USER') or hasAuthority('ADMIN')")
    public ResponseEntity<Response> getUserConversations() {
        Response response = chatService.getUserConversations(currentUserEmail());
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @GetMapping("/conversations/{conversationId}")
    @PreAuthorize("hasAuthority('USER') or hasAuthority('ADMIN')")
    public ResponseEntity<Response> getConversation(@PathVariable Long conversationId) {
        Response response = chatService.getConversation(currentUserEmail(), conversationId);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @DeleteMapping("/conversations/{conversationId}")
    @PreAuthorize("hasAuthority('USER') or hasAuthority('ADMIN')")
    public ResponseEntity<Response> deleteConversation(@PathVariable Long conversationId) {
        Response response = chatService.deleteConversation(currentUserEmail(), conversationId);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @GetMapping("/conversations/{conversationId}/messages")
    @PreAuthorize("hasAuthority('USER') or hasAuthority('ADMIN')")
    public ResponseEntity<Response> getMessages(
            @PathVariable Long conversationId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size
    ) {
        Response response = chatService.getMessages(currentUserEmail(), conversationId, page, size);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @PostMapping(value = "/conversations/{conversationId}/messages", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('USER') or hasAuthority('ADMIN')")
    public ResponseEntity<Response> sendMessage(
            @PathVariable Long conversationId,
            @Valid @RequestBody SendChatMessageRequest request
    ) {
        Response response = chatService.sendMessage(currentUserEmail(), conversationId, request);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @PostMapping(value = "/conversations/{conversationId}/messages", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("hasAuthority('USER') or hasAuthority('ADMIN')")
    public SseEmitter sendMessageStream(
            @PathVariable Long conversationId,
            @Valid @RequestBody SendChatMessageRequest request
    ) {
        SseEmitter emitter = new SseEmitter(40_000L);
        String email = currentUserEmail();
        try {
            chatReplyExecutor.execute(() -> streamReply(emitter, email, conversationId, request));
        } catch (RejectedExecutionException exception) {
            completeQuietly(emitter, errorResponse(429, "AI assistant is busy. Please try again in a moment."));
        }
        return emitter;
    }

    private void streamReply(SseEmitter emitter, String email, Long conversationId, SendChatMessageRequest request) {
        try {
            Response response = chatService.sendMessage(email, conversationId, request, delta -> {
                try {
                    emitter.send(SseEmitter.event().name("delta").data(objectMapper.writeValueAsString(java.util.Map.of("text", delta))));
                } catch (Exception exception) {
                    throw new IllegalStateException(exception);
                }
            });
            if (response.getStatusCode() >= 400) {
                emitter.send(SseEmitter.event().name("error").data(objectMapper.writeValueAsString(response)));
            } else {
                emitter.send(SseEmitter.event().name("done").data(objectMapper.writeValueAsString(response)));
            }
            emitter.complete();
        } catch (Exception exception) {
            completeQuietly(emitter, errorResponse(500, "Failed to process your message. Please try again later."));
        }
    }

    private Response errorResponse(int status, String message) {
        Response response = new Response();
        response.setStatusCode(status);
        response.setMessage(message);
        return response;
    }

    private void completeQuietly(SseEmitter emitter, Response response) {
        try {
            emitter.send(SseEmitter.event().name("error").data(objectMapper.writeValueAsString(response)));
            emitter.complete();
        } catch (Exception exception) {
            emitter.completeWithError(exception);
        }
    }

    private String currentUserEmail() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication.getName();
    }
}
