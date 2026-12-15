package com.armastay.service.interfaces;

import com.armastay.dto.Response;

public interface IReviewService {
    Response addReview(Long userId, Long roomId, Integer rating, String comment);
    Response getRoomReviews(Long roomId);
    Response getUserReviews(Long userId);
    Response deleteReview(Long reviewId, Long actorUserId);
    Response updateReview(Long reviewId, Long actorUserId, Integer rating, String comment);
} 