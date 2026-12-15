import React, { useCallback, useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import ApiService from '../../service/ApiService';
import { BlockSkeleton } from '../common/BlockState';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import { HonestyRing } from '../booking_rooms/HonestyBlock';
import ReviewDisputes from './ReviewDisputes';
import '../../styles/landlord.css';

const errorText = (error) => error.response?.data?.message || error.message;

/**
 * Host view of the honesty check: every promise from the description with its status, the quotes,
 * days left before flags become public, a public reply per flag and a link to edit the description.
 */
const LandlordHonestyPage = () => {
    const { roomId } = useParams();
    const navigate = useNavigate();
    const { t, locale } = useUiLocale();
    const [report, setReport] = useState(null);
    const [error, setError] = useState('');
    const [loading, setLoading] = useState(true);
    const [replyFor, setReplyFor] = useState(null);
    const [replyText, setReplyText] = useState('');

    const load = useCallback(async () => {
        try {
            const response = await ApiService.getLandlordHonesty(roomId, locale);
            setReport(response.data || null);
        } catch (loadError) {
            if (loadError.response?.status === 404) {
                setReport(null);
            } else {
                setError(errorText(loadError));
            }
        } finally {
            setLoading(false);
        }
    }, [roomId, locale]);

    useEffect(() => {
        load();
    }, [load]);

    const openReply = (claim) => {
        setReplyFor(claim.aspect);
        setReplyText(claim.hostReply || '');
    };

    const saveReply = async () => {
        setError('');
        try {
            await ApiService.replyToHonestyFlag(roomId, replyFor, replyText);
            setReplyFor(null);
            await load();
        } catch (saveError) {
            // The server explains in English; the host gets the rule in their language.
            setError(saveError.response?.status === 400 ? t(COPY.honesty.replyInvalid) : errorText(saveError));
        }
    };

    const claims = report?.claims || [];
    const mentions = report?.guestsOftenMention || [];

    return (
        <div className="landlord-page honesty-page">
            <button type="button" className="ghost-btn" onClick={() => navigate('/landlord')}>
                ← {t(COPY.honesty.back)}
            </button>
            <h1>{t(COPY.honesty.hostTitle)}</h1>
            <p className="price-suggestions-lead">{t(COPY.honesty.hostLead)}</p>
            {error && <p className="error-message">{error}</p>}
            {loading && !report && <BlockSkeleton lines={5} />}
            {!loading && !report && !error && <p>{t(COPY.honesty.empty)}</p>}
            {report && (
                <>
                    <div className="honesty-summary">
                        {report.honestyIndex !== null && report.honestyIndex !== undefined
                            ? <HonestyRing value={report.honestyIndex} label={t(COPY.honesty.index)} />
                            : <span className="honesty-muted">{t(COPY.honesty.noIndex)}</span>}
                        <div>
                            <strong>{t(COPY.honesty.reportStatus[report.status] || { en: report.status })}</strong>
                            <p className="honesty-muted">
                                {report.status === 'DRAFT_FOR_HOST' && report.daysUntilPublic !== null && report.daysUntilPublic !== undefined
                                    ? t(COPY.honesty.daysLeft, report.daysUntilPublic)
                                    : report.status === 'PUBLISHED' ? t(COPY.honesty.published) : ''}
                            </p>
                        </div>
                        <button type="button" className="landlord-primary-btn" onClick={() => navigate(`/landlord/listings/${roomId}`)}>
                            {t(COPY.honesty.editDescription)}
                        </button>
                    </div>
                    <table className="honesty-table">
                        <thead>
                            <tr>
                                <th>{t(COPY.honesty.colPromise)}</th>
                                <th>{t(COPY.honesty.colStatus)}</th>
                                <th>{t(COPY.honesty.colVotes)}</th>
                                <th />
                            </tr>
                        </thead>
                        <tbody>
                            {claims.map((claim) => (
                                <tr key={claim.aspect} className={`honesty-row honesty-row-${claim.status.toLowerCase()}`}>
                                    <td>
                                        <strong>{claim.aspectLabel}</strong>
                                        <div className="honesty-muted">
                                            «{claim.sourceQuote}»
                                            {claim.source === 'AMENITY' && <> · {t(COPY.amenities.tickedPromise)}</>}
                                        </div>
                                        {(claim.quotes || []).map((quote) => (
                                            <blockquote key={quote}>«{quote}»</blockquote>
                                        ))}
                                        {claim.hostReply && replyFor !== claim.aspect && (
                                            <p className="honesty-host-reply"><strong>{t(COPY.honesty.hostReply)}:</strong> {claim.hostReply}</p>
                                        )}
                                        {replyFor === claim.aspect && (
                                            <div className="honesty-reply-form">
                                                <textarea
                                                    value={replyText}
                                                    maxLength={300}
                                                    placeholder={t(COPY.honesty.replyPlaceholder)}
                                                    aria-label={t(COPY.honesty.replyPlaceholder)}
                                                    onChange={(event) => setReplyText(event.target.value)}
                                                />
                                                <div>
                                                    <button type="button" className="landlord-primary-btn" onClick={saveReply} disabled={!replyText.trim()}>
                                                        {t(COPY.honesty.save)}
                                                    </button>
                                                    <button type="button" className="ghost-btn" onClick={() => setReplyFor(null)}>
                                                        {t(COPY.honesty.cancel)}
                                                    </button>
                                                </div>
                                            </div>
                                        )}
                                    </td>
                                    <td>
                                        {t(COPY.honesty.status[claim.status])}
                                        {claim.dismissed && <div className="honesty-muted">{t(COPY.honesty.dismissed)}</div>}
                                    </td>
                                    <td>{claim.supporting} / {claim.contradicting}</td>
                                    <td>
                                        {(claim.status === 'CONTRADICTED' || claim.status === 'DISPUTED') && replyFor !== claim.aspect && (
                                            <button type="button" className="ghost-btn" onClick={() => openReply(claim)}>
                                                {t(COPY.honesty.reply)}
                                            </button>
                                        )}
                                    </td>
                                </tr>
                            ))}
                        </tbody>
                    </table>
                    <ReviewDisputes roomId={roomId} />
                    {mentions.length > 0 && (
                        <div className="honesty-mentions">
                            <h3>{t(COPY.honesty.oftenMention)}</h3>
                            <ul>
                                {mentions.map((item) => (
                                    <li key={item.aspect}>
                                        <strong>{item.aspectLabel}</strong> — {t(COPY.honesty.complaintsCount, item.complaints)}
                                        {item.example && <span className="honesty-muted"> «{item.example}»</span>}
                                    </li>
                                ))}
                            </ul>
                        </div>
                    )}
                </>
            )}
        </div>
    );
};

export default LandlordHonestyPage;
