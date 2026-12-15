import React, { useCallback, useEffect, useState } from 'react';
import ApiService from '../../service/ApiService';
import { BlockError } from '../common/BlockState';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';

const ERRORS = { 409: 'already', 429: 'limit' };

/**
 * Host side of review trust: the wave notice and "Dispute" for a review behind a flag. Every such review looks the
 * same here: the host never learns whose review weighs less or why. Nothing is shown when there is nothing to say.
 */
const ReviewDisputes = ({ roomId }) => {
    const { t, locale } = useUiLocale();
    const [view, setView] = useState(null);
    const [loadFailed, setLoadFailed] = useState(false);
    const [openFor, setOpenFor] = useState(null);
    const [text, setText] = useState('');
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState(null);

    const load = useCallback(async () => {
        try {
            const response = await ApiService.getReviewDisputes(roomId, locale);
            setView(response?.data || null);
            setLoadFailed(false);
        } catch (loadError) {
            setView(null);
            setLoadFailed(loadError.response?.status !== 404);
        }
    }, [roomId, locale]);

    useEffect(() => {
        load();
    }, [load]);

    const send = async () => {
        setBusy(true);
        setError(null);
        try {
            await ApiService.disputeReview(roomId, openFor, text);
            setOpenFor(null);
            setText('');
            await load();
        } catch (sendError) {
            setError(ERRORS[sendError.response?.status] || 'failed');
        } finally {
            setBusy(false);
        }
    };

    const reviews = view?.reviews || [];
    if (loadFailed) {
        return <BlockError title={t(COPY.common.disputesFailed)} onRetry={load} />;
    }
    if (!view || (!view.burst && reviews.length === 0)) {
        return null;
    }

    return (
        <section className="review-disputes" aria-label={t(COPY.trust.hostTitle)}>
            {view.burst && (
                <div className="review-burst-notice" role="status">
                    <p>{t(COPY.trust.burst)}</p>
                    {(view.heldFlags || []).length > 0 && <p>{t(COPY.trust.held)}: {view.heldFlags.join(', ')}</p>}
                </div>
            )}
            {reviews.length > 0 && (
                <>
                    <h3>{t(COPY.trust.hostTitle)}</h3>
                    <p className="honesty-muted">{t(COPY.trust.hostLead)} {t(COPY.trust.disputesLeft, view.disputesLeft)}</p>
                    {error && <p className="error-message" role="alert">{t(COPY.trust[error])}</p>}
                    <ul className="review-dispute-list">
                        {reviews.map((review) => (
                            <li key={review.reviewId}>
                                <div className="honesty-muted">★ {review.rating} · {review.date}{review.aspects.length > 0 && ` · ${review.aspects.join(', ')}`}</div>
                                {review.quotes.map((quote) => <blockquote key={quote}>«{quote}»</blockquote>)}
                                {review.dispute && (
                                    <p>
                                        <strong>{t(COPY.trust.status[review.dispute])}</strong>
                                        {review.disputeReason && <span> — {review.disputeReason}</span>}
                                    </p>
                                )}
                                {!review.dispute && openFor !== review.reviewId && view.disputesLeft > 0 && (
                                    <button type="button" className="ghost-btn"
                                        onClick={() => { setOpenFor(review.reviewId); setText(''); setError(null); }}>
                                        {t(COPY.trust.dispute)}
                                    </button>
                                )}
                                {openFor === review.reviewId && (
                                    <div className="honesty-reply-form">
                                        <textarea value={text} maxLength={500} placeholder={t(COPY.trust.disputeText)}
                                            aria-label={t(COPY.trust.disputeText)} onChange={(event) => setText(event.target.value)} />
                                        <div>
                                            <button type="button" className="landlord-primary-btn" onClick={send} disabled={busy || !text.trim()}>
                                                {t(COPY.trust.send)}
                                            </button>
                                            <button type="button" className="ghost-btn" onClick={() => setOpenFor(null)}>{t(COPY.trust.cancel)}</button>
                                        </div>
                                    </div>
                                )}
                            </li>
                        ))}
                    </ul>
                </>
            )}
        </section>
    );
};

export default ReviewDisputes;
