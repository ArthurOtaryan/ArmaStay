import React, { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import ApiService from '../../service/ApiService';
import { HOST_REPLY_COPY as C } from '../../constants/hostReplyCopy';
import { formatUiDate } from '../../constants/uiLocale';
import { useUiLocale } from '../../context/UiLocaleContext';
import '../../styles/landlord.css';

const MAX = 1000;

const ReviewReplyCard = ({ review, onSaved }) => {
    const { t, locale } = useUiLocale();
    const [editing, setEditing] = useState(false);
    const [text, setText] = useState(review.hostReply || '');
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState('');

    const save = async () => {
        setBusy(true);
        setError('');
        try {
            const response = await ApiService.replyToReview(review.id, text);
            onSaved(response.review || { ...review, hostReply: text.trim() });
            setEditing(false);
        } catch (e) {
            setError(e.response?.data?.message || t(C.failed));
        } finally {
            setBusy(false);
        }
    };

    const remove = async () => {
        setBusy(true);
        setError('');
        try {
            await ApiService.removeReviewReply(review.id);
            onSaved({ ...review, hostReply: null, hostReplyAt: null });
            setText('');
        } catch (e) {
            setError(t(C.failed));
        } finally {
            setBusy(false);
        }
    };

    return (
        <li className="host-review">
            <div className="host-review-head">
                <span className="host-review-stars" aria-label={`${review.rating} / 5`}>{'★'.repeat(review.rating)}{'☆'.repeat(5 - review.rating)}</span>
                <span>{review.user?.firstName} · {formatUiDate(review.createdAt, locale)}</span>
                {review.room?.id && <Link to={`/room-details-book/${review.room.id}`}>#{review.room.id}</Link>}
                {!review.hostReply && <span className="host-review-badge">{t(C.noReply)}</span>}
            </div>
            <p className="host-review-comment">{review.comment}</p>
            {editing ? (
                <div className="host-review-form">
                    <textarea value={text} maxLength={MAX} rows={3} placeholder={t(C.placeholder)} onChange={(e) => setText(e.target.value)} aria-label={t(C.reply)} />
                    <small>{text.length}/{MAX}</small>
                    <div>
                        <button type="button" className="landlord-primary-btn" disabled={busy || !text.trim()} onClick={save}>{t(C.save)}</button>
                        <button type="button" className="ghost-btn" disabled={busy} onClick={() => { setEditing(false); setText(review.hostReply || ''); }}>{t(C.cancel)}</button>
                    </div>
                </div>
            ) : review.hostReply ? (
                <div className="review-host-reply">
                    <strong>{t(C.fromHost)}</strong>
                    <p>{review.hostReply}</p>
                    <button type="button" className="ghost-btn" disabled={busy} onClick={() => setEditing(true)}>{t(C.edit)}</button>
                    <button type="button" className="ghost-btn" disabled={busy} onClick={remove}>{t(C.remove)}</button>
                </div>
            ) : (
                <button type="button" className="landlord-primary-btn" onClick={() => setEditing(true)}>{t(C.reply)}</button>
            )}
            {error && <p className="host-review-error" role="alert">{error}</p>}
        </li>
    );
};

const LandlordReviewsPage = () => {
    const { t } = useUiLocale();
    const [reviews, setReviews] = useState(null);
    const [failed, setFailed] = useState(false);

    const load = useCallback(async () => {
        try {
            const response = await ApiService.getLandlordReviews();
            setReviews(response.reviewList || []);
        } catch (e) {
            setFailed(true);
        }
    }, []);

    useEffect(() => {
        load();
    }, [load]);

    const replace = (updated) => setReviews((list) => list.map((item) => (item.id === updated.id ? { ...item, ...updated } : item)));
    const waiting = (reviews || []).filter((review) => !review.hostReply).length;

    return (
        <div className="landlord-page host-reviews-page">
            <h2>{t(C.pageTitle)}</h2>
            <p className="landlord-subtitle">{t(C.pageHint)}</p>
            {failed && <p role="alert">{t(C.loadFailed)}</p>}
            {reviews && reviews.length === 0 && <p>{t(C.empty)}</p>}
            {waiting > 0 && <p className="host-review-waiting">{t(C.unanswered, waiting)}</p>}
            <ul className="host-review-list">
                {(reviews || []).map((review) => <ReviewReplyCard key={review.id} review={review} onSaved={replace} />)}
            </ul>
        </div>
    );
};

export default LandlordReviewsPage;
