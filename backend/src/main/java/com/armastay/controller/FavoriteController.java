package com.armastay.controller;

import com.armastay.dto.Response;
import com.armastay.security.AuthenticatedUserResolver;
import com.armastay.service.interfaces.IFavoriteService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The signed-in user's own favorites; there is no way to name another user (SecurityConfig: authenticated). */
@RestController
@RequestMapping("/favorites")
public class FavoriteController {

    public record NoteRequest(String note) {
    }

    private final IFavoriteService favoriteService;
    private final AuthenticatedUserResolver authenticatedUserResolver;

    public FavoriteController(IFavoriteService favoriteService, AuthenticatedUserResolver authenticatedUserResolver) {
        this.favoriteService = favoriteService;
        this.authenticatedUserResolver = authenticatedUserResolver;
    }

    @GetMapping
    public ResponseEntity<Response> list(@RequestParam(required = false) String lang) {
        return reply(favoriteService.list(authenticatedUserResolver.requireCurrentUser(), lang));
    }

    @PostMapping("/{roomId}")
    public ResponseEntity<Response> add(@PathVariable Long roomId) {
        return reply(favoriteService.add(authenticatedUserResolver.requireCurrentUser(), roomId));
    }

    @DeleteMapping("/{roomId}")
    public ResponseEntity<Response> remove(@PathVariable Long roomId) {
        return reply(favoriteService.remove(authenticatedUserResolver.requireCurrentUser(), roomId));
    }

    /** For a card whose listing was deleted: it has no room id any more. */
    @DeleteMapping("/entries/{favoriteId}")
    public ResponseEntity<Response> removeEntry(@PathVariable Long favoriteId) {
        return reply(favoriteService.removeEntry(authenticatedUserResolver.requireCurrentUser(), favoriteId));
    }

    /** Body: {"note": "..."} (up to 200 characters; blank removes the note). */
    @PutMapping("/{roomId}/note")
    public ResponseEntity<Response> note(@PathVariable Long roomId, @RequestBody NoteRequest request) {
        return reply(favoriteService.updateNote(authenticatedUserResolver.requireCurrentUser(), roomId, request.note()));
    }

    private static ResponseEntity<Response> reply(Response response) {
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }
}
