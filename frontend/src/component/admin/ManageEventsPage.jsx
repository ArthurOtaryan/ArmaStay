import React, { useCallback, useEffect, useState } from 'react';
import ApiService from '../../service/ApiService';
import { safeHref } from '../../service/safeUrl';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import EventManualForm from './EventManualForm';
import EventStatusActions from './EventStatusActions';
import '../../styles/admin.css';

const FILTERS = [
    { value: 'PENDING_REVIEW', label: 'pending' },
    { value: 'APPROVED', label: 'approved' },
    { value: 'REJECTED', label: 'rejected' },
    { value: 'RESCHEDULED', label: 'rescheduled' },
    { value: 'CANCELLED', label: 'cancelled' },
    { value: '', label: 'all' }
];

const errorText = (error) => error.response?.data?.message || error.message;

const STATUS_COPY = {
    PENDING_REVIEW: COPY.events.pending,
    APPROVED: COPY.events.approved,
    REJECTED: COPY.events.rejected,
    RESCHEDULED: COPY.events.rescheduled,
    CANCELLED: COPY.events.cancelled
};

function dates(event) {
    return event.endsOn && event.endsOn !== event.startsOn ? `${event.startsOn} – ${event.endsOn}` : event.startsOn;
}

function EventFacts({ event, t }) {
    return (
        <>
            <h3>
                {event.title}
                {event.demo && <span className="event-badge event-badge-demo">{t(COPY.events.demo)}</span>}
            </h3>
            <p className="event-meta">
                {[dates(event), event.city, event.venueName, event.category].filter(Boolean).join(' · ')}
            </p>
            {event.venueApproximate && <p className="event-note">{t(COPY.events.approximate)}</p>}
            <p className="event-meta">
                {t(COPY.events.popularity)}: {event.popularity}/5 · {event.audienceScope}
                {event.extractionConfidence != null && ` · ${Math.round(event.extractionConfidence * 100)}%`}
            </p>
            {event.popularityReason && <p className="event-reason">{event.popularityReason}</p>}
            {event.sourceUrl && (
                <p className="event-meta">
                    {t(COPY.events.source)}: <a href={safeHref(event.sourceUrl)} target="_blank" rel="noopener noreferrer">{event.sourceName || event.sourceUrl}</a>
                </p>
            )}
            {event.sourceExcerpt && (
                <details className="event-proof">
                    <summary>{t(COPY.events.proof)}</summary>
                    <q>{event.sourceExcerpt}</q>
                </details>
            )}
        </>
    );
}

const ManageEventsPage = () => {
    const { t } = useUiLocale();
    const [status, setStatus] = useState('PENDING_REVIEW');
    const [events, setEvents] = useState([]);
    const [error, setError] = useState('');
    const [notice, setNotice] = useState('');
    const [text, setText] = useState('');
    const [url, setUrl] = useState('');
    const [busy, setBusy] = useState(false);
    const [preview, setPreview] = useState([]);
    const [chosen, setChosen] = useState([]);
    const [hints, setHints] = useState([]);

    useEffect(() => {
        Promise.resolve(ApiService.getEventSourceHints && ApiService.getEventSourceHints())
            .then((response) => setHints(response?.eventList || []))
            .catch(() => setHints([]));
    }, []);

    const load = useCallback(async () => {
        try {
            const response = await ApiService.getAdminEvents(status);
            setEvents(response.eventList || []);
        } catch (loadError) {
            setError(errorText(loadError));
        }
    }, [status]);

    useEffect(() => {
        load();
    }, [load]);

    const decide = async (eventId, action) => {
        setError('');
        try {
            await ApiService.setEventStatus(eventId, action);
            await load();
        } catch (decideError) {
            setError(errorText(decideError));
        }
    };

    const extract = async (formEvent) => {
        formEvent.preventDefault();
        setError('');
        setNotice('');
        setBusy(true);
        try {
            const response = await ApiService.extractEvents(text.trim() ? { text } : { url });
            const found = response.eventList || [];
            setPreview(found);
            setChosen(found.map(() => true));
            setNotice(response.message || '');
        } catch (extractError) {
            setPreview([]);
            setError(extractError.response?.status === 503 ? t(COPY.events.aiUnavailable) : errorText(extractError));
        } finally {
            setBusy(false);
        }
    };

    const saveChosen = async () => {
        setError('');
        try {
            await ApiService.saveExtractedEvents(preview.filter((_, index) => chosen[index]));
            setPreview([]);
            setText('');
            setUrl('');
            setNotice(t(COPY.events.saved));
            setStatus('PENDING_REVIEW');
            await load();
        } catch (saveError) {
            setError(errorText(saveError));
        }
    };

    const runPricing = async () => {
        setError('');
        setBusy(true);
        try {
            const response = await ApiService.runPriceSuggestions();
            setNotice(t(COPY.events.pricingDone, response.data?.created || 0, response.data?.updated || 0));
        } catch (pricingError) {
            setError(errorText(pricingError));
        } finally {
            setBusy(false);
        }
    };

    const collect = async () => {
        setError('');
        setBusy(true);
        try {
            const response = await ApiService.runEventCollector();
            setNotice(t(COPY.events.collected, response.data?.pages || 0, response.data?.saved || 0));
            await load();
        } catch (collectError) {
            setError(errorText(collectError));
        } finally {
            setBusy(false);
        }
    };

    return (
        <div className="admin-page events-page">
            <h1 className="welcome-message">{t(COPY.events.title)}</h1>
            <p className="admin-lead">{t(COPY.events.lead)}</p>
            {error && <p className="error-message">{error}</p>}
            {notice && <p className="success-message">{notice}</p>}

            <section className="events-extract">
                <h2>{t(COPY.events.extractTitle)}</h2>
                <p className="admin-lead">{t(COPY.events.extractHint)}</p>
                <form onSubmit={extract}>
                    <textarea
                        value={text}
                        onChange={(e) => setText(e.target.value)}
                        placeholder={t(COPY.events.textPlaceholder)}
                        rows={5}
                    />
                    <input type="url" value={url} onChange={(e) => setUrl(e.target.value)} placeholder="https://" />
                    <div className="events-actions">
                        <button type="submit" className="hotel-action-button" disabled={busy || (!text.trim() && !url.trim())}>
                            {busy ? t(COPY.events.extracting) : t(COPY.events.extract)}
                        </button>
                        <button type="button" className="events-secondary" onClick={collect} disabled={busy}>
                            {t(COPY.events.collect)}
                        </button>
                        <button type="button" className="events-secondary" onClick={runPricing} disabled={busy}>
                            {t(COPY.events.runPricing)}
                        </button>
                    </div>
                </form>
                {preview.length > 0 && (
                    <div className="events-preview">
                        <h2>{t(COPY.events.preview)}</h2>
                        {preview.map((event, index) => (
                            <label key={`${event.title}-${event.startsOn}`} className="event-card event-card-preview">
                                <input
                                    type="checkbox"
                                    checked={chosen[index] || false}
                                    onChange={() => setChosen((prev) => prev.map((value, i) => (i === index ? !value : value)))}
                                />
                                <div><EventFacts event={event} t={t} /></div>
                            </label>
                        ))}
                        <button type="button" className="hotel-action-button" onClick={saveChosen} disabled={!chosen.some(Boolean)}>
                            {t(COPY.events.saveSelected)}
                        </button>
                    </div>
                )}
            </section>

            <EventManualForm
                onSaved={async () => {
                    setError('');
                    setNotice(t(COPY.events.saved));
                    setStatus('PENDING_REVIEW');
                    await load();
                }}
                onError={setError}
            />

            <div className="events-filters" role="group">
                {FILTERS.map((filter) => (
                    <button
                        key={filter.label}
                        type="button"
                        className={`events-filter${status === filter.value ? ' is-active' : ''}`}
                        aria-pressed={status === filter.value}
                        onClick={() => setStatus(filter.value)}
                    >
                        {t(COPY.events[filter.label])}
                    </button>
                ))}
            </div>

            {hints.length > 0 && (
                <section className="events-hints">
                    <h3>{t(COPY.events.hintsTitle)}</h3>
                    <p className="admin-lead">{t(COPY.events.hintsLead)}</p>
                    <ul>
                        {hints.map((hint) => (
                            <li key={hint.id}>
                                {hint.title} · {dates(hint)} · {t(COPY.events.missingSince, hint.missingFromSourceSince)}
                                {hint.sourceUrl && <> · <a href={safeHref(hint.sourceUrl)} target="_blank" rel="noopener noreferrer">{t(COPY.events.source)}</a></>}
                            </li>
                        ))}
                    </ul>
                </section>
            )}

            {events.length === 0 && <p className="admin-lead">{t(COPY.events.empty)}</p>}
            <div className="events-list">
                {events.map((event) => (
                    <article key={event.id} className="event-card">
                        <div className="event-body"><EventFacts event={event} t={t} /></div>
                        <div className="events-actions">
                            <span className={`event-badge event-status-${event.status?.toLowerCase()}`}>{STATUS_COPY[event.status] ? t(STATUS_COPY[event.status]) : event.status}</span>
                            <EventStatusActions
                                event={event}
                                onDone={async (text) => {
                                    setError('');
                                    setNotice(text);
                                    await load();
                                }}
                                onError={setError}
                            />
                            {(event.status === 'PENDING_REVIEW' || event.status === 'REJECTED') && (
                                <button type="button" className="hotel-action-button" onClick={() => decide(event.id, 'approve')}>
                                    {t(COPY.events.approve)}
                                </button>
                            )}
                            {(event.status === 'PENDING_REVIEW' || event.status === 'APPROVED') && (
                                <button type="button" className="events-secondary" onClick={() => decide(event.id, 'reject')}>
                                    {t(COPY.events.reject)}
                                </button>
                            )}
                        </div>
                    </article>
                ))}
            </div>
        </div>
    );
};

export default ManageEventsPage;
