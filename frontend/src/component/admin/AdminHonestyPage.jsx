import React, { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import ApiService from '../../service/ApiService';
import { BlockSkeleton } from '../common/BlockState';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import { HonestyRing } from '../booking_rooms/HonestyBlock';
import '../../styles/landlord.css';

const errorText = (error) => error.response?.data?.message || error.message;

/** "2 | Very noisy" → {rating: 2, text: "Very noisy"}; a line without a rating keeps rating null. */
export const parseReviewLines = (value) => value
    .split(/\r?\n/)
    .map((line) => line.trim())
    .filter(Boolean)
    .map((line) => {
        const match = line.match(/^([1-5])\s*\|\s*(.+)$/);
        return match ? { rating: Number(match[1]), text: match[2] } : { rating: null, text: line };
    });

/** Admin: honesty reports with flags and quotes, dismissing a flag with a reason, recompute, and a text check. */
const AdminHonestyPage = () => {
    const navigate = useNavigate();
    const { t, locale } = useUiLocale();
    const [status, setStatus] = useState('');
    const [rows, setRows] = useState([]);
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState('');
    const [reasons, setReasons] = useState({});
    const [backfill, setBackfill] = useState(null);
    const [description, setDescription] = useState('');
    const [reviewsText, setReviewsText] = useState('');
    const [preview, setPreview] = useState(null);
    const [previewBusy, setPreviewBusy] = useState(false);

    const load = useCallback(async () => {
        try {
            const response = await ApiService.getAdminHonesty(status, locale);
            setRows(response.data || []);
        } catch (loadError) {
            setError(errorText(loadError));
        } finally {
            setLoading(false);
        }
    }, [status, locale]);

    useEffect(() => {
        load();
    }, [load]);

    const dismiss = async (roomId, aspect) => {
        const key = `${roomId}:${aspect}`;
        setError('');
        try {
            await ApiService.dismissHonestyFlag(roomId, aspect, reasons[key] || '');
            setReasons((current) => ({ ...current, [key]: '' }));
            await load();
        } catch (dismissError) {
            setError(errorText(dismissError));
        }
    };

    const removeReply = async (roomId, aspect) => {
        setError('');
        try {
            await ApiService.removeHonestyReply(roomId, aspect);
            await load();
        } catch (removeError) {
            setError(errorText(removeError));
        }
    };

    const runBackfill = async () => {
        setError('');
        try {
            await ApiService.startHonestyBackfill(13000);
        } catch (startError) {
            if (startError.response?.status !== 409) {
                setError(errorText(startError));
            }
        }
        try {
            const response = await ApiService.getHonestyBackfill();
            setBackfill(response.data || null);
        } catch (statusError) {
            setError(errorText(statusError));
        }
    };

    const runPreview = async () => {
        setError('');
        setPreview(null);
        setPreviewBusy(true);
        try {
            const response = await ApiService.previewHonesty(description, parseReviewLines(reviewsText), locale);
            setPreview(response.data || null);
        } catch (previewError) {
            setError(previewError.response?.status === 503 ? t(COPY.honesty.providerDown) : errorText(previewError));
        } finally {
            setPreviewBusy(false);
        }
    };

    return (
        <div className="landlord-page honesty-page">
            <button type="button" className="ghost-btn" onClick={() => navigate('/admin')}>← {t(COPY.honesty.adminBack)}</button>
            <h1>{t(COPY.honesty.adminTitle)}</h1>
            <div className="honesty-admin-toolbar">
                <select value={status} onChange={(event) => setStatus(event.target.value)} aria-label={t(COPY.honesty.colStatus)}>
                    <option value="">{t(COPY.honesty.filterAll)}</option>
                    <option value="DRAFT_FOR_HOST">{t(COPY.honesty.reportStatus.DRAFT_FOR_HOST)}</option>
                    <option value="PUBLISHED">{t(COPY.honesty.reportStatus.PUBLISHED)}</option>
                </select>
                <button type="button" className="ghost-btn" onClick={runBackfill}>{t(COPY.honesty.backfill)}</button>
                {backfill && <span className="honesty-muted">{t(COPY.honesty.backfillState, backfill)}</span>}
            </div>
            {error && <p className="error-message">{error}</p>}
            {loading && rows.length === 0 && <BlockSkeleton lines={5} />}
            {!loading && !error && rows.length === 0 && <p>{t(COPY.honesty.adminEmpty)}</p>}
            {rows.map((row) => {
                const flags = (row.claims || []).filter((claim) => claim.status === 'CONTRADICTED');
                return (
                    <article key={row.roomId} className="honesty-admin-card">
                        <header>
                            <div>
                                <strong>{row.hotelName || `#${row.roomId}`}</strong>
                                {row.city && <span className="honesty-muted"> · {row.city}</span>}
                                <div className="honesty-muted">
                                    {t(COPY.honesty.reportStatus[row.status] || { en: row.status })}
                                    {row.daysUntilPublic !== null && row.daysUntilPublic !== undefined && ` · ${t(COPY.honesty.daysLeft, row.daysUntilPublic)}`}
                                </div>
                            </div>
                            {row.honestyIndex !== null && row.honestyIndex !== undefined
                                ? <HonestyRing value={row.honestyIndex} label={t(COPY.honesty.index)} />
                                : <span className="honesty-muted">{t(COPY.honesty.noIndex)}</span>}
                        </header>
                        {flags.map((claim) => {
                            const key = `${row.roomId}:${claim.aspect}`;
                            return (
                                <div key={claim.aspect} className="honesty-admin-flag">
                                    <strong>{claim.aspectLabel}</strong>: «{claim.sourceQuote}»{claim.source === 'AMENITY' ? ' (ticked amenity)' : ''} — {claim.supporting} / {claim.contradicting}
                                    {claim.dismissed && <span className="honesty-muted"> ({t(COPY.honesty.dismissed)})</span>}
                                    {(claim.quotes || []).map((quote) => <blockquote key={quote}>«{quote}»</blockquote>)}
                                    {claim.hostReply && (
                                        <p className="honesty-host-reply">
                                            <strong>{t(COPY.honesty.hostReply)}:</strong> {claim.hostReply}{' '}
                                            <button type="button" className="ghost-btn" onClick={() => removeReply(row.roomId, claim.aspect)}>
                                                {t(COPY.honesty.removeReply)}
                                            </button>
                                        </p>
                                    )}
                                    {!claim.dismissed && (
                                        <>
                                            <input
                                                value={reasons[key] || ''}
                                                placeholder={t(COPY.honesty.dismissReason)}
                                                aria-label={t(COPY.honesty.dismissReason)}
                                                onChange={(event) => setReasons((current) => ({ ...current, [key]: event.target.value }))}
                                            />
                                            <button type="button" className="ghost-btn" disabled={!(reasons[key] || '').trim()}
                                                onClick={() => dismiss(row.roomId, claim.aspect)}>
                                                {t(COPY.honesty.dismiss)}
                                            </button>
                                        </>
                                    )}
                                </div>
                            );
                        })}
                    </article>
                );
            })}

            <section className="honesty-preview">
                <h2>{t(COPY.honesty.previewTitle)}</h2>
                <label>
                    {t(COPY.honesty.previewDescription)}
                    <textarea value={description} maxLength={6000} onChange={(event) => setDescription(event.target.value)} />
                </label>
                <label>
                    {t(COPY.honesty.previewReviews)}
                    <textarea value={reviewsText} onChange={(event) => setReviewsText(event.target.value)} />
                </label>
                <button type="button" className="landlord-primary-btn" onClick={runPreview} disabled={previewBusy || !description.trim()}>
                    {previewBusy ? t(COPY.common.loading) : t(COPY.honesty.previewRun)}
                </button>
                {preview && (
                    <div className="honesty-preview-result">
                        <p className="honesty-muted">{t(COPY.honesty.previewStats, preview.stats || {})}</p>
                        {preview.honestyIndex !== null && preview.honestyIndex !== undefined && (
                            <HonestyRing value={preview.honestyIndex} label={t(COPY.honesty.index)} />
                        )}
                        <table className="honesty-table">
                            <tbody>
                                {(preview.claims || []).map((claim) => (
                                    <tr key={claim.aspect} className={`honesty-row honesty-row-${claim.status.toLowerCase()}`}>
                                        <td>
                                            <strong>{claim.aspectLabel}</strong>: «{claim.sourceQuote}»
                                            {claim.guestText && <div>{claim.guestText}</div>}
                                            {(claim.quotes || []).map((quote) => <blockquote key={quote}>«{quote}»</blockquote>)}
                                        </td>
                                        <td>{t(COPY.honesty.status[claim.status])}</td>
                                        <td>{claim.supporting} / {claim.contradicting}</td>
                                    </tr>
                                ))}
                            </tbody>
                        </table>
                        {(preview.guestsOftenMention || []).length > 0 && (
                            <ul>
                                {preview.guestsOftenMention.map((item) => (
                                    <li key={item.aspect}>{item.aspectLabel} — {t(COPY.honesty.complaintsCount, item.complaints)}</li>
                                ))}
                            </ul>
                        )}
                    </div>
                )}
            </section>
        </div>
    );
};

export default AdminHonestyPage;
