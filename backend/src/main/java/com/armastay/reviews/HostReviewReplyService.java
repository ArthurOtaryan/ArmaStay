package com.armastay.reviews;

import com.armastay.dto.Response;
import com.armastay.dto.ReviewDTO;
import com.armastay.entity.Review;
import com.armastay.entity.User;
import com.armastay.repository.ReviewRepository;
import com.armastay.utils.Utils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * The host answers a guest review in public, under the review. Only the owner of the listing may answer; another
 * host gets "not found", so the call does not even tell that the review exists. The review itself never changes.
 */
@Service
public class HostReviewReplyService {

    public static final int MAX_LENGTH = 1000;

    private final ReviewRepository reviews;
    private final Clock clock;

    public HostReviewReplyService(ReviewRepository reviews, Clock clock) {
        this.reviews = reviews;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Response myReviews(User host) {
        List<ReviewDTO> list = reviews.findForOwner(host.getId()).stream()
                .map(review -> Utils.mapReviewEntityToReviewDTO(review, true))
                .toList();
        Response response = reply(200, "successful");
        response.setReviewList(list);
        return response;
    }

    @Transactional
    public Response reply(User host, Long reviewId, String text) {
        String clean = text == null ? "" : text.strip();
        if (clean.isEmpty()) {
            return reply(400, "Write a reply");
        }
        if (clean.length() > MAX_LENGTH) {
            return reply(400, "The reply is too long (" + MAX_LENGTH + " characters at most)");
        }
        Optional<Review> review = own(host, reviewId);
        if (review.isEmpty()) {
            return reply(404, "Review not found");
        }
        review.get().setHostReply(clean);
        review.get().setHostReplyAt(LocalDateTime.now(clock));
        Response response = reply(200, "successful");
        response.setReview(Utils.mapReviewEntityToReviewDTO(reviews.save(review.get()), true));
        return response;
    }

    @Transactional
    public Response remove(User host, Long reviewId) {
        Optional<Review> review = own(host, reviewId);
        if (review.isEmpty()) {
            return reply(404, "Review not found");
        }
        review.get().setHostReply(null);
        review.get().setHostReplyAt(null);
        reviews.save(review.get());
        return reply(200, "successful");
    }

    private Optional<Review> own(User host, Long reviewId) {
        if (host == null || reviewId == null) {
            return Optional.empty();
        }
        return reviews.findWithAuthorsByIds(List.of(reviewId)).stream()
                .filter(review -> review.getRoom() != null && review.getRoom().getOwner() != null
                        && host.getId().equals(review.getRoom().getOwner().getId()))
                .findFirst();
    }

    private static Response reply(int status, String message) {
        Response response = new Response();
        response.setStatusCode(status);
        response.setMessage(message);
        return response;
    }
}
