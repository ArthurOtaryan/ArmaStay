import React, { useState, useEffect, useCallback } from 'react';
import ApiService from '../../service/ApiService';
import UserAvatar from './UserAvatar';
import { COPY } from '../../constants/uiCopy';
import { formatUiDate } from '../../constants/uiLocale';
import { useUiLocale } from '../../context/UiLocaleContext';
import { HOST_REPLY_COPY } from '../../constants/hostReplyCopy';
import './ReviewSection.css';

const ReviewSection = ({ roomId, userId }) => {
    const { locale, t } = useUiLocale();
    const [reviews, setReviews] = useState([]);
    const [newReview, setNewReview] = useState({ rating: 5, comment: '' });
    const [error, setError] = useState(null);
    const [success, setSuccess] = useState(null);
    const [isLoading, setIsLoading] = useState(true);
    const [editingReview, setEditingReview] = useState(null);

    const fetchReviews = useCallback(async () => {
        try {
            const response = await ApiService.getRoomReviews(roomId);
            if (response.statusCode === 200) {
                setReviews(response.reviewList || []);
            }
        } catch (loadError) {
            setError(t(COPY.review.loadFail));
        } finally {
            setIsLoading(false);
        }
    }, [roomId, t]);

    useEffect(() => {
        fetchReviews();
    }, [fetchReviews]);

    const isUserReview = (review) => {
        return review?.user?.id === userId;
    };

    const handleSubmit = async (e) => {
        e.preventDefault();
        try {
            let response;
            if (editingReview) {
                response = await ApiService.updateReview(editingReview.id, newReview.rating, newReview.comment);
            } else {
                response = await ApiService.addReview(userId, roomId, newReview.rating, newReview.comment);
            }

            if (response.statusCode === 200) {
                setSuccess(editingReview ? t(COPY.review.updated) : t(COPY.review.added));
                setNewReview({ rating: 5, comment: '' });
                setEditingReview(null);
                fetchReviews();
            }
        } catch (saveError) {
            setError(saveError.response?.data?.message || t(COPY.review.saveFail));
        }
    };

    const handleDelete = async (reviewId) => {
        if (!window.confirm(t(COPY.review.deleteAsk))) {
            return;
        }
        try {
            const response = await ApiService.deleteReview(reviewId);
            if (response.statusCode === 200) {
                setSuccess(t(COPY.review.deleted));
                fetchReviews();
            }
        } catch (deleteError) {
            setError(deleteError.response?.data?.message || t(COPY.review.deleteFail));
        }
    };

    const handleEdit = (review) => {
        setEditingReview(review);
        setNewReview({
            rating: review.rating,
            comment: review.comment
        });
    };

    const handleCancelEdit = () => {
        setEditingReview(null);
        setNewReview({ rating: 5, comment: '' });
    };

    const handleRatingChange = (rating) => {
        setNewReview(prev => ({ ...prev, rating }));
    };

    if (isLoading) {
        return <div className="reviews-loading">{t(COPY.review.loading)}</div>;
    }

    return (
        <div className="reviews-section">
            <h3>{t(COPY.review.title)}</h3>
            {error && <div className="error-message">{error}</div>}
            {success && <div className="success-message">{success}</div>}

            {!userId ? (
                <p className="review-sign-in">{t(COPY.review.signInToReview)}</p>
            ) : (
            <form onSubmit={handleSubmit} className="review-form">
                <div className="rating-input">
                    <label>{t(COPY.review.rating)}</label>
                    <div className="star-rating">
                        {[1, 2, 3, 4, 5].map((star) => (
                            <span
                                key={star}
                                className={`star ${star <= newReview.rating ? 'active' : ''}`}
                                onClick={() => handleRatingChange(star)}
                            >
                                ★
                            </span>
                        ))}
                    </div>
                </div>
                <div className="comment-input">
                    <label>{t(COPY.review.comment)}</label>
                    <textarea
                        value={newReview.comment}
                        onChange={(e) => setNewReview(prev => ({ ...prev, comment: e.target.value }))}
                        placeholder={t(COPY.review.placeholder)}
                        required
                    />
                </div>
                <div className="review-form-buttons">
                    <button type="submit" className="submit-review">
                        {editingReview ? t(COPY.review.update) : t(COPY.review.submit)}
                    </button>
                    {editingReview && (
                        <button type="button" className="cancel-review" onClick={handleCancelEdit}>
                            {t(COPY.common.cancel)}
                        </button>
                    )}
                </div>
            </form>
            )}

            <div className="reviews-list">
                {reviews.length === 0 ? (
                    <p>{t(COPY.review.empty)}</p>
                ) : (
                    reviews.map((review) => (
                        <div key={review.id} className="review-item">
                            <UserAvatar user={review.user} size={40} />
                            <div className="review-body">
                                <div className="review-header">
                                    <div className="review-rating">
                                        {[...Array(5)].map((_, index) => (
                                            <span
                                                key={index}
                                                className={`star ${index < review.rating ? 'active' : ''}`}
                                            >
                                                ★
                                            </span>
                                        ))}
                                    </div>
                                    <div className="review-actions">
                                        <div className="review-date">
                                            {formatUiDate(review.createdAt, locale)}
                                        </div>
                                        {isUserReview(review) && (
                                            <div className="review-controls">
                                                <button
                                                    type="button"
                                                    className="edit-review"
                                                    onClick={() => handleEdit(review)}
                                                >
                                                    {t(COPY.common.edit)}
                                                </button>
                                                <button
                                                    type="button"
                                                    className="delete-review"
                                                    onClick={() => handleDelete(review.id)}
                                                >
                                                    {t(COPY.common.delete)}
                                                </button>
                                            </div>
                                        )}
                                    </div>
                                </div>
                                <p className="review-comment">{review.comment}</p>
                                <div className="review-user">
                                    {review.user?.firstName} {review.user?.lastName}
                                </div>
                                {review.hostReply && (
                                    <div className="review-host-reply">
                                        <strong>{t(HOST_REPLY_COPY.fromHost)}</strong>
                                        <p>{review.hostReply}</p>
                                    </div>
                                )}
                            </div>
                        </div>
                    ))
                )}
            </div>
        </div>
    );
};

export default ReviewSection;
