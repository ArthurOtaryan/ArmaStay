import React, { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import ApiService from '../../service/ApiService';
import { BlockSkeleton } from '../common/BlockState';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import '../../styles/landlord.css';

const errorText = (error) => error.response?.data?.message || error.message;

/** One review: weight, flags, linked group, stay and payment, earlier decisions and the two decision buttons. */
export const TrustReview = ({ review, onDecide }) => {
    const { t } = useUiLocale();
    const [reason, setReason] = useState('');
    const [busy, setBusy] = useState(false);
    if (!review) {
        return null;
    }
    const decide = async (counts) => {
        setBusy(true);
        try {
            if (await onDecide(review.reviewId, counts, reason.trim())) {
                setReason('');
            }
        } finally {
            setBusy(false);
        }
    };
    const stays = review.stays || [];
    return (
        <div className="trust-review">
            <div className="honesty-muted">
                ★ {review.rating} · {review.date} · {t(COPY.trust.weight)}: {review.weight ?? '—'}
                {review.clusterSize > 1 && <> · {t(COPY.trust.group)}: {review.clusterSize}</>}
            </div>
            <blockquote>«{review.comment}»</blockquote>
            <div className="trust-flags">
                {(review.flags || []).map((flag) => (
                    <span key={flag} className="honesty-badge">{t(COPY.trust.flags[flag] || { en: flag })}</span>
                ))}
            </div>
            <div className="honesty-muted">
                {t(COPY.trust.stay)}: {stays.length === 0 ? t(COPY.trust.noStay) : stays
                    .map((stay) => `${stay.checkIn} – ${stay.checkOut} (${t(stay.paidOnline ? COPY.trust.paid : COPY.trust.notPaid)})`).join('; ')}
            </div>
            {(review.decisions || []).map((decision) => (
                <div key={decision.at} className="honesty-muted">
                    {t(COPY.trust.decided)}: {t(decision.counts ? COPY.trust.count : COPY.trust.exclude)} — {decision.reason}
                </div>
            ))}
            <input value={reason} maxLength={500} placeholder={t(COPY.trust.reason)} aria-label={t(COPY.trust.reason)}
                onChange={(event) => setReason(event.target.value)} />
            <div className="trust-actions">
                <button type="button" className="ghost-btn" disabled={busy || !reason.trim()} onClick={() => decide(true)}>
                    {t(COPY.trust.count)}
                </button>
                <button type="button" className="ghost-btn" disabled={busy || !reason.trim()} onClick={() => decide(false)}>
                    {t(COPY.trust.exclude)}
                </button>
            </div>
        </div>
    );
};

/** Admin: listings with an unusual wave, the queue of host disputes, and every review of a listing with its weight. */
const AdminReviewTrustPage = () => {
    const navigate = useNavigate();
    const { t, locale } = useUiLocale();
    const [queue, setQueue] = useState(null);
    const [room, setRoom] = useState(null);
    const [error, setError] = useState('');

    const load = useCallback(async () => {
        try {
            const response = await ApiService.getReviewTrustQueue(locale);
            setQueue(response.data || { bursts: [], disputes: [] });
        } catch (loadError) {
            setError(errorText(loadError));
        }
    }, [locale]);

    useEffect(() => {
        load();
    }, [load]);

    const run = async (action) => {
        setError('');
        try {
            const response = await action();
            if (response?.data?.reviews) {
                setRoom((current) => (current && current.roomId !== response.data.roomId ? current : response.data));
            }
            await load();
            return true;
        } catch (actionError) {
            setError(errorText(actionError));
            return false;
        }
    };

    const open = async (roomId) => {
        setError('');
        try {
            const response = await ApiService.getReviewTrustRoom(roomId);
            setRoom(response.data);
        } catch (openError) {
            setError(errorText(openError));
        }
    };

    const decide = (reviewId, counts, reason) => run(() => ApiService.decideReviewTrust(reviewId, counts, reason));
    const name = (row) => `${row.hotelName || `#${row.roomId}`}${row.city ? ` · ${row.city}` : ''}`;

    return (
        <div className="landlord-page honesty-page">
            <button type="button" className="ghost-btn" onClick={() => navigate('/admin')}>← {t(COPY.honesty.adminBack)}</button>
            <h1>{t(COPY.trust.adminMenu)}</h1>
            <p className="price-suggestions-lead">{t(COPY.trust.adminLead)}</p>
            {error && <p className="error-message" role="alert">{error}</p>}
            {!queue && !error && <BlockSkeleton lines={5} />}
            {queue && (
                <>
                    <h2>{t(COPY.trust.bursts)}</h2>
                    {queue.bursts.length === 0 && <p>{t(COPY.trust.noBursts)}</p>}
                    {queue.bursts.map((burst) => (
                        <article key={burst.roomId} className="honesty-admin-card">
                            <strong>{name(burst)}</strong>
                            <p>{t(COPY.trust.burstLine, { negative: burst.negativeCount, usual: burst.usualCount })}</p>
                            {burst.heldFlags.length > 0 && <p className="honesty-muted">{t(COPY.trust.held)}: {burst.heldFlags.join(', ')}</p>}
                            <div className="trust-actions">
                                <button type="button" className="ghost-btn" onClick={() => open(burst.roomId)}>{t(COPY.trust.showReviews)}</button>
                                <button type="button" className="landlord-primary-btn"
                                    onClick={() => run(() => ApiService.closeReviewBurst(burst.roomId, ''))}>
                                    {t(COPY.trust.closeBurst)}
                                </button>
                            </div>
                        </article>
                    ))}
                    <h2>{t(COPY.trust.newcomers)}</h2>
                    <p className="honesty-muted">{t(COPY.trust.newcomersWhy)}</p>
                    {(queue.newcomers || []).length === 0 && <p>{t(COPY.trust.noNewcomers)}</p>}
                    {(queue.newcomers || []).map((row) => (
                        <article key={row.roomId} className="honesty-admin-card">
                            <strong>{name(row)}</strong>
                            <p className="honesty-muted">{t(COPY.trust.held)}: {row.flags.join(', ')}</p>
                            <button type="button" className="ghost-btn" onClick={() => open(row.roomId)}>{t(COPY.trust.showReviews)}</button>
                        </article>
                    ))}
                    <h2>{t(COPY.trust.disputes)}</h2>
                    {queue.disputes.length === 0 && <p>{t(COPY.trust.noDisputes)}</p>}
                    {queue.disputes.map((dispute) => (
                        <article key={dispute.disputeId} className="honesty-admin-card">
                            <strong>{name(dispute)}</strong>
                            <p>{t(COPY.trust.hostSays)}: «{dispute.text}»</p>
                            <TrustReview review={dispute.review} onDecide={decide} />
                            <button type="button" className="ghost-btn" onClick={() => open(dispute.roomId)}>{t(COPY.trust.showReviews)}</button>
                        </article>
                    ))}
                </>
            )}
            {room && (
                <section className="honesty-preview" aria-label={t(COPY.trust.showReviews)}>
                    <h2>{t(COPY.trust.showReviews)}: {name(room)}</h2>
                    {room.reviews.map((review) => <TrustReview key={review.reviewId} review={review} onDecide={decide} />)}
                </section>
            )}
        </div>
    );
};

export default AdminReviewTrustPage;
