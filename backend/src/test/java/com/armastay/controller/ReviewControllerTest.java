package com.armastay.controller;

import com.armastay.dto.Response;
import com.armastay.entity.Review;
import com.armastay.entity.User;
import com.armastay.security.AuthenticatedUserResolver;
import com.armastay.service.interfaces.IReviewService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.test.context.support.WithMockUser;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReviewControllerTest {

    @Mock
    private IReviewService reviewService;

    @Mock
    private AuthenticatedUserResolver authenticatedUserResolver;

    @InjectMocks
    private ReviewController reviewController;

    private Review testReview;
    private Response successResponse;
    private Response errorResponse;

    @BeforeEach
    void setUp() {
        testReview = new Review();
        testReview.setId(1L);
        testReview.setRating(5);
        testReview.setComment("Great experience!");

        successResponse = new Response(200, "Success", testReview);
        errorResponse = new Response(400, "Error", null);
    }

    private User currentUser(Long id) {
        User user = new User();
        user.setId(id);
        return user;
    }

    @Test
    @WithMockUser(authorities = {"USER"})
    void addReview_UsesAuthenticatedUserNotQueryParam() {
        when(authenticatedUserResolver.requireCurrentUser()).thenReturn(currentUser(1L));
        when(reviewService.addReview(1L, 1L, 5, "Great experience!")).thenReturn(successResponse);

        ResponseEntity<Response> response = reviewController.addReview(99L, 1L, 5, "Great experience!");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(successResponse, response.getBody());
        verify(reviewService).addReview(1L, 1L, 5, "Great experience!");
        verify(reviewService, never()).addReview(eq(99L), anyLong(), anyInt(), anyString());
    }

    @Test
    @WithMockUser(authorities = {"USER"})
    void addReview_Error() {
        when(authenticatedUserResolver.requireCurrentUser()).thenReturn(currentUser(1L));
        when(reviewService.addReview(anyLong(), anyLong(), anyInt(), anyString()))
            .thenReturn(errorResponse);

        ResponseEntity<Response> response = reviewController.addReview(1L, 1L, 5, "Great experience!");

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals(errorResponse, response.getBody());
        verify(reviewService).addReview(1L, 1L, 5, "Great experience!");
    }

    @Test
    void getRoomReviews_Success() {
        Response listResponse = new Response(200, "Success", Collections.singletonList(testReview));
        when(reviewService.getRoomReviews(anyLong())).thenReturn(listResponse);

        ResponseEntity<Response> response = reviewController.getRoomReviews(1L);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(listResponse, response.getBody());
        verify(reviewService).getRoomReviews(1L);
    }

    @Test
    @WithMockUser(authorities = {"USER"})
    void getUserReviews_Success() {
        when(authenticatedUserResolver.requireCurrentUser()).thenReturn(currentUser(1L));
        Response listResponse = new Response(200, "Success", Collections.singletonList(testReview));
        when(reviewService.getUserReviews(1L)).thenReturn(listResponse);

        ResponseEntity<Response> response = reviewController.getUserReviews(1L);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(listResponse, response.getBody());
        verify(reviewService).getUserReviews(1L);
    }

    @Test
    void getUserReviews_RejectsOtherUser() {
        when(authenticatedUserResolver.requireCurrentUser()).thenReturn(currentUser(1L));

        ResponseEntity<Response> response = reviewController.getUserReviews(2L);

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        verify(reviewService, never()).getUserReviews(anyLong());
    }

    @Test
    @WithMockUser(authorities = {"USER"})
    void deleteReview_Success() {
        when(authenticatedUserResolver.requireCurrentUser()).thenReturn(currentUser(1L));
        when(reviewService.deleteReview(1L, 1L)).thenReturn(successResponse);

        ResponseEntity<Response> response = reviewController.deleteReview(1L);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(successResponse, response.getBody());
        verify(reviewService).deleteReview(1L, 1L);
    }

    @Test
    @WithMockUser(authorities = {"USER"})
    void updateReview_Success() {
        when(authenticatedUserResolver.requireCurrentUser()).thenReturn(currentUser(1L));
        when(reviewService.updateReview(1L, 1L, 5, "Updated review"))
            .thenReturn(successResponse);

        ResponseEntity<Response> response = reviewController.updateReview(1L, 5, "Updated review");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(successResponse, response.getBody());
        verify(reviewService).updateReview(1L, 1L, 5, "Updated review");
    }
}
