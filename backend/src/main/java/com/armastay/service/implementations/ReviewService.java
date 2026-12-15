package com.armastay.service.implementations;

import com.armastay.dto.Response;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.Review;
import com.armastay.entity.Room;
import com.armastay.entity.User;
import com.armastay.exception.OurException;
import com.armastay.repository.BookingRepository;
import com.armastay.repository.ReviewRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.repository.UserRepository;
import com.armastay.service.interfaces.IReviewService;
import com.armastay.utils.Utils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

@Service
public class ReviewService implements IReviewService {

    @Autowired
    private ReviewRepository reviewRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private RoomRepository roomRepository;
    @Autowired
    private BookingRepository bookingRepository;
    // Rebuilds the review summary after the commit; a no-op publisher in hand-built tests.
    @Autowired(required = false)
    private org.springframework.context.ApplicationEventPublisher eventPublisher = event -> { };

    /** Same limit as the reviews.comment column, so a long text is a 400 instead of a database 500. */
    static final int MAX_COMMENT_LENGTH = 1000;

    private static String requireValidComment(String comment) {
        String trimmed = comment == null ? "" : comment.trim();
        if (trimmed.isEmpty()) {
            throw new OurException("Please write a short comment", 400);
        }
        if (trimmed.length() > MAX_COMMENT_LENGTH) {
            throw new OurException("Comment must not exceed " + MAX_COMMENT_LENGTH + " characters", 400);
        }
        return trimmed;
    }

    @Override
    public Response addReview(Long userId, Long roomId, Integer rating, String comment) {
        Response response = new Response();
        try {
            User user = userRepository.findById(userId)
                    .orElseThrow(() -> new OurException("User not found"));
            Room room = roomRepository.findById(roomId)
                    .orElseThrow(() -> new OurException("Room not found"));

            LocalDate today = LocalDate.now(ZoneId.of("Asia/Yerevan"));
            if (!bookingRepository.existsByRoomIdAndUserIdAndStatusAndCheckOutDateLessThanEqual(
                    roomId, userId, BookingStatus.CONFIRMED, today)) {
                throw new OurException("You can only review a stay after checkout", 403);
            }

            if (reviewRepository.existsByUserIdAndRoomId(userId, roomId)) {
                throw new OurException("You have already reviewed this room", 409);
            }

            Review review = new Review();
            review.setUser(user);
            review.setRoom(room);
            review.setRating(rating);
            review.setComment(requireValidComment(comment));

            Review savedReview = reviewRepository.save(review);
            roomRepository.refreshRatingStats(roomId);
            eventPublisher.publishEvent(new com.armastay.reviews.ReviewsChangedEvent(roomId));
            response.setStatusCode(200);
            response.setMessage("Review added successfully");
            response.setReview(Utils.mapReviewEntityToReviewDTO(savedReview));

        } catch (OurException e) {
            response.setStatusCode(e.getStatusCode());
            response.setMessage(e.getMessage());
        } catch (IllegalArgumentException e) {
            // Review.setRating rejects values outside 1..5.
            response.setStatusCode(400);
            response.setMessage(e.getMessage());
        } catch (Exception e) {
            response.setStatusCode(500);
            response.setMessage("Error adding review");
        }
        return response;
    }

    @Override
    public Response getRoomReviews(Long roomId) {
        Response response = new Response();
        try {
            List<Review> reviews = reviewRepository.findByRoomId(roomId);
            response.setStatusCode(200);
            response.setMessage("Reviews retrieved successfully");
            response.setReviewList(reviews.stream()
                    .map(review -> Utils.mapReviewEntityToReviewDTO(review, true))
                    .toList());

        } catch (Exception e) {
            response.setStatusCode(500);
            response.setMessage("Error retrieving reviews");
        }
        return response;
    }

    @Override
    public Response getUserReviews(Long userId) {
        Response response = new Response();
        try {
            List<Review> reviews = reviewRepository.findByUserId(userId);
            response.setStatusCode(200);
            response.setMessage("User reviews retrieved successfully");
            response.setReviewList(reviews.stream()
                    .map(Utils::mapReviewEntityToReviewDTO)
                    .toList());

        } catch (Exception e) {
            response.setStatusCode(500);
            response.setMessage("Error retrieving user reviews");
        }
        return response;
    }

    @Override
    public Response deleteReview(Long reviewId, Long actorUserId) {
        Response response = new Response();
        try {
            Review review = reviewRepository.findByIdWithDetails(reviewId)
                    .orElseThrow(() -> new OurException("Review not found"));
            if (!ownsReview(review, actorUserId)) {
                response.setStatusCode(403);
                response.setMessage("You can only delete your own review");
                return response;
            }
            reviewRepository.delete(review);
            if (review.getRoom() != null) {
                roomRepository.refreshRatingStats(review.getRoom().getId());
                eventPublisher.publishEvent(new com.armastay.reviews.ReviewsChangedEvent(review.getRoom().getId()));
            }
            response.setStatusCode(200);
            response.setMessage("Review deleted successfully");

        } catch (OurException e) {
            response.setStatusCode(e.getStatusCode());
            response.setMessage(e.getMessage());
        } catch (Exception e) {
            response.setStatusCode(500);
            response.setMessage("Error deleting review");
        }
        return response;
    }

    @Override
    public Response updateReview(Long reviewId, Long actorUserId, Integer rating, String comment) {
        Response response = new Response();
        try {
            Review review = reviewRepository.findByIdWithDetails(reviewId)
                    .orElseThrow(() -> new OurException("Review not found"));
            if (!ownsReview(review, actorUserId)) {
                response.setStatusCode(403);
                response.setMessage("You can only update your own review");
                return response;
            }

            review.setRating(rating);
            review.setComment(requireValidComment(comment));

            Review updatedReview = reviewRepository.save(review);
            if (review.getRoom() != null) {
                roomRepository.refreshRatingStats(review.getRoom().getId());
                eventPublisher.publishEvent(new com.armastay.reviews.ReviewsChangedEvent(review.getRoom().getId()));
            }
            response.setStatusCode(200);
            response.setMessage("Review updated successfully");
            response.setReview(Utils.mapReviewEntityToReviewDTO(updatedReview));

        } catch (OurException e) {
            response.setStatusCode(e.getStatusCode());
            response.setMessage(e.getMessage());
        } catch (IllegalArgumentException e) {
            // Review.setRating rejects values outside 1..5.
            response.setStatusCode(400);
            response.setMessage(e.getMessage());
        } catch (Exception e) {
            response.setStatusCode(500);
            response.setMessage("Error updating review");
        }
        return response;
    }

    private static boolean ownsReview(Review review, Long actorUserId) {
        return review.getUser() != null && review.getUser().getId() != null
                && review.getUser().getId().equals(actorUserId);
    }
} 