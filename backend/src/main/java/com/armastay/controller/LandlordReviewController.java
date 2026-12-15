package com.armastay.controller;

import com.armastay.dto.Response;
import com.armastay.reviews.HostReviewReplyService;
import com.armastay.security.AuthenticatedUserResolver;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Reviews of the host's listings and the host's public replies to them. */
@RestController
@RequestMapping("/landlord/reviews")
@PreAuthorize("hasAuthority('LANDLORD')")
public class LandlordReviewController {

    private final HostReviewReplyService replies;
    private final AuthenticatedUserResolver users;

    public LandlordReviewController(HostReviewReplyService replies, AuthenticatedUserResolver users) {
        this.replies = replies;
        this.users = users;
    }

    public record ReplyRequest(String text) {
    }

    @GetMapping
    public ResponseEntity<Response> mine() {
        return answer(replies.myReviews(users.requireCurrentUser()));
    }

    @PutMapping("/{reviewId}/reply")
    public ResponseEntity<Response> reply(@PathVariable Long reviewId, @RequestBody(required = false) ReplyRequest body) {
        return answer(replies.reply(users.requireCurrentUser(), reviewId, body == null ? null : body.text()));
    }

    @DeleteMapping("/{reviewId}/reply")
    public ResponseEntity<Response> remove(@PathVariable Long reviewId) {
        return answer(replies.remove(users.requireCurrentUser(), reviewId));
    }

    private static ResponseEntity<Response> answer(Response response) {
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }
}
