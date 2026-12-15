package com.armastay.service;

import com.armastay.dto.Response;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.Booking;
import com.armastay.entity.Review;
import com.armastay.entity.Room;
import com.armastay.entity.User;
import com.armastay.exception.OurException;
import com.armastay.repository.BookingRepository;
import com.armastay.repository.ReviewRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.repository.UserRepository;
import com.armastay.service.implementations.ReviewService;
import com.armastay.utils.Utils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReviewServiceTest {

    @Mock
    private ReviewRepository reviewRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private RoomRepository roomRepository;

    @Mock
    private BookingRepository bookingRepository;

    @InjectMocks
    private ReviewService reviewService;

    private User user;
    private Room room;
    private Review review;
    private Booking booking;

    @BeforeEach
    void setUp() {
        user = new User();
        user.setId(1L);
        user.setEmail("test@example.com");
        user.setFirstName("John");
        user.setLastName("Doe");

        room = new Room();
        room.setId(1L);
        room.setRoomType("Deluxe");
        room.setAddress("123 Test Street");

        booking = new Booking();
        booking.setUser(user);
        booking.setRoom(room);
        room.setBookings(List.of(booking));

        review = new Review();
        review.setId(1L);
        review.setUser(user);
        review.setRoom(room);
        review.setRating(5);
        review.setComment("Great room!");
    }

    @Test
    void addReview_Success() {
        // Arrange
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(roomRepository.findById(1L)).thenReturn(Optional.of(room));
        when(bookingRepository.existsByRoomIdAndUserIdAndStatusAndCheckOutDateLessThanEqual(
                eq(1L), eq(1L), eq(BookingStatus.CONFIRMED), any(LocalDate.class))).thenReturn(true);
        when(reviewRepository.existsByUserIdAndRoomId(1L, 1L)).thenReturn(false);
        when(reviewRepository.save(any(Review.class))).thenReturn(review);

        // Act
        Response response = reviewService.addReview(1L, 1L, 5, "Great room!");

        // Assert
        assertEquals(200, response.getStatusCode());
        assertEquals("Review added successfully", response.getMessage());
        assertNotNull(response.getReview());
        verify(reviewRepository).save(any(Review.class));
        verify(roomRepository).refreshRatingStats(1L);
    }

    @Test
    void addReview_UserNotFound() {
        // Arrange
        when(userRepository.findById(1L)).thenReturn(Optional.empty());

        // Act
        Response response = reviewService.addReview(1L, 1L, 5, "Great room!");

        // Assert
        assertEquals(404, response.getStatusCode());
        assertEquals("User not found", response.getMessage());
        verify(reviewRepository, never()).save(any(Review.class));
    }

    @Test
    void addReview_RoomNotFound() {
        // Arrange
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(roomRepository.findById(1L)).thenReturn(Optional.empty());

        // Act
        Response response = reviewService.addReview(1L, 1L, 5, "Great room!");

        // Assert
        assertEquals(404, response.getStatusCode());
        assertEquals("Room not found", response.getMessage());
        verify(reviewRepository, never()).save(any(Review.class));
    }

    @Test
    void addReview_NoBooking() {
        // Arrange
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(roomRepository.findById(1L)).thenReturn(Optional.of(room));
        when(bookingRepository.existsByRoomIdAndUserIdAndStatusAndCheckOutDateLessThanEqual(
                eq(1L), eq(1L), eq(BookingStatus.CONFIRMED), any(LocalDate.class))).thenReturn(false);

        // Act
        Response response = reviewService.addReview(1L, 1L, 5, "Great room!");

        // Assert
        assertEquals(403, response.getStatusCode());
        assertEquals("You can only review a stay after checkout", response.getMessage());
        verify(reviewRepository, never()).save(any(Review.class));
    }

    @Test
    void addReview_AlreadyReviewed() {
        // Arrange
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(roomRepository.findById(1L)).thenReturn(Optional.of(room));
        when(bookingRepository.existsByRoomIdAndUserIdAndStatusAndCheckOutDateLessThanEqual(
                eq(1L), eq(1L), eq(BookingStatus.CONFIRMED), any(LocalDate.class))).thenReturn(true);
        when(reviewRepository.existsByUserIdAndRoomId(1L, 1L)).thenReturn(true);

        // Act
        Response response = reviewService.addReview(1L, 1L, 5, "Great room!");

        // Assert
        assertEquals(409, response.getStatusCode());
        assertEquals("You have already reviewed this room", response.getMessage());
        verify(reviewRepository, never()).save(any(Review.class));
    }

    @Test
    void getRoomReviews_Success() {
        // Arrange
        List<Review> reviews = Arrays.asList(review);
        when(reviewRepository.findByRoomId(1L)).thenReturn(reviews);

        // Act
        Response response = reviewService.getRoomReviews(1L);

        // Assert
        assertEquals(200, response.getStatusCode());
        assertEquals("Reviews retrieved successfully", response.getMessage());
        assertNotNull(response.getReviewList());
        assertEquals(1, response.getReviewList().size());
    }

    @Test
    void getUserReviews_Success() {
        // Arrange
        List<Review> reviews = Arrays.asList(review);
        when(reviewRepository.findByUserId(1L)).thenReturn(reviews);

        // Act
        Response response = reviewService.getUserReviews(1L);

        // Assert
        assertEquals(200, response.getStatusCode());
        assertEquals("User reviews retrieved successfully", response.getMessage());
        assertNotNull(response.getReviewList());
        assertEquals(1, response.getReviewList().size());
    }

    @Test
    void deleteReview_Success() {
        // Arrange
        when(reviewRepository.findByIdWithDetails(1L)).thenReturn(Optional.of(review));

        // Act
        Response response = reviewService.deleteReview(1L, 1L);

        // Assert
        assertEquals(200, response.getStatusCode());
        assertEquals("Review deleted successfully", response.getMessage());
        verify(reviewRepository).delete(review);
    }

    @Test
    void deleteReview_NotFound() {
        // Arrange
        when(reviewRepository.findByIdWithDetails(1L)).thenReturn(Optional.empty());

        // Act
        Response response = reviewService.deleteReview(1L, 1L);

        // Assert
        assertEquals(404, response.getStatusCode());
        assertEquals("Review not found", response.getMessage());
        verify(reviewRepository, never()).delete(any(Review.class));
    }

    @Test
    void updateReview_Success() {
        // Arrange
        when(reviewRepository.findByIdWithDetails(1L)).thenReturn(Optional.of(review));
        when(reviewRepository.save(any(Review.class))).thenReturn(review);

        // Act
        Response response = reviewService.updateReview(1L, 1L, 4, "Updated comment");

        // Assert
        assertEquals(200, response.getStatusCode());
        assertEquals("Review updated successfully", response.getMessage());
        assertNotNull(response.getReview());
        verify(reviewRepository).save(any(Review.class));
    }

    @Test
    void updateReview_NotFound() {
        // Arrange
        when(reviewRepository.findByIdWithDetails(1L)).thenReturn(Optional.empty());

        // Act
        Response response = reviewService.updateReview(1L, 1L, 4, "Updated comment");

        // Assert
        assertEquals(404, response.getStatusCode());
        assertEquals("Review not found", response.getMessage());
        verify(reviewRepository, never()).save(any(Review.class));
    }

    @Test
    void deleteReview_RejectsNonOwner() {
        User other = new User();
        other.setId(2L);
        review.setUser(other);
        when(reviewRepository.findByIdWithDetails(1L)).thenReturn(Optional.of(review));

        Response response = reviewService.deleteReview(1L, 1L);

        assertEquals(403, response.getStatusCode());
        verify(reviewRepository, never()).delete(any(Review.class));
    }

    @Test
    void updateReview_RejectsNonOwner() {
        User other = new User();
        other.setId(2L);
        review.setUser(other);
        when(reviewRepository.findByIdWithDetails(1L)).thenReturn(Optional.of(review));

        Response response = reviewService.updateReview(1L, 1L, 4, "Updated comment");

        assertEquals(403, response.getStatusCode());
        verify(reviewRepository, never()).save(any(Review.class));
    }

    @Test
    void addReview_RejectsTooLongComment() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(roomRepository.findById(1L)).thenReturn(Optional.of(room));
        when(bookingRepository.existsByRoomIdAndUserIdAndStatusAndCheckOutDateLessThanEqual(
                eq(1L), eq(1L), eq(BookingStatus.CONFIRMED), any(LocalDate.class))).thenReturn(true);
        when(reviewRepository.existsByUserIdAndRoomId(1L, 1L)).thenReturn(false);

        Response response = reviewService.addReview(1L, 1L, 5, "x".repeat(1001));

        assertEquals(400, response.getStatusCode());
        verify(reviewRepository, never()).save(any(Review.class));
    }

    @Test
    void addReview_RejectsRatingOutsideOneToFive() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(roomRepository.findById(1L)).thenReturn(Optional.of(room));
        when(bookingRepository.existsByRoomIdAndUserIdAndStatusAndCheckOutDateLessThanEqual(
                eq(1L), eq(1L), eq(BookingStatus.CONFIRMED), any(LocalDate.class))).thenReturn(true);
        when(reviewRepository.existsByUserIdAndRoomId(1L, 1L)).thenReturn(false);

        Response response = reviewService.addReview(1L, 1L, 7, "Nice");

        assertEquals(400, response.getStatusCode());
        verify(reviewRepository, never()).save(any(Review.class));
    }
}
