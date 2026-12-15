import React, { useState } from 'react';
import ApiService from '../../service/ApiService';
import { COPY } from '../../constants/uiCopy';
import { labelCity } from '../../constants/geoLabels';
import { useUiLocale } from '../../context/UiLocaleContext';
import { useMoney } from '../../context/FxRatesContext';
import { queryToForm } from './routeQuery';

const hours1 = (value) => (Math.round(Number(value || 0) * 10) / 10).toLocaleString();

/**
 * "11 days in Armenia from 5 June, nature and monasteries, two of us" → up to three trips (SUG-6): stops with nights,
 * a sentence about each place, events on the way, the lodging price. "Open on the map" fills the route form above
 * with that trip (start and finish included) and plans it — then stops can be removed, added or given other nights.
 */
const TripSuggestPanel = ({ baseForm, onChoose }) => {
    const { t, locale } = useUiLocale();
    const { formatMoney } = useMoney();
    const [text, setText] = useState('');
    const [state, setState] = useState({ busy: false, message: '', answer: null });

    const submit = async (event) => {
        event.preventDefault();
        if (!text.trim()) {
            return;
        }
        if (!ApiService.isAuthenticated()) {
            setState({ busy: false, message: t(COPY.trips.needsLogin), answer: null });
            return;
        }
        setState({ busy: true, message: '', answer: null });
        try {
            const response = await ApiService.suggestTripText(text.trim());
            const answer = response.data;
            setState({ busy: false, message: answer?.variants?.length ? '' : t(COPY.trips.noTrip), answer });
        } catch (error) {
            const data = error.response?.data?.data;
            const problems = (data?.problems || []).map((code) => {
                const known = COPY.trips.problem[code] || COPY.routes.problem[code];
                return known ? t(known) : null;
            }).filter(Boolean);
            const message = problems.length ? problems.join(' ') : (error.response?.data?.message || t(COPY.trips.failed));
            setState({ busy: false, message, answer: null });
        }
    };

    const open = (link) => {
        const search = link.includes('?') ? link.slice(link.indexOf('?')) : '';
        const form = queryToForm(search, baseForm);
        if (form) {
            onChoose(form, search);
        }
    };

    const interests = (state.answer?.request?.interests || [])
        .map((code) => (COPY.trips.interest[code] ? t(COPY.trips.interest[code]) : null)).filter(Boolean).join(', ');
    const anyUnchecked = state.answer?.variants?.some((variant) => variant.stops.some((stop) => stop.places.some((place) => !place.reviewed)));

    return (
        <section className="trip-suggest" aria-labelledby="trip-suggest-title">
            <form onSubmit={submit}>
                <h2 id="trip-suggest-title">{t(COPY.trips.title)}</h2>
                <p className="route-note">{t(COPY.trips.lead)}</p>
                <div className="route-describe-row">
                    <textarea aria-label={t(COPY.trips.title)} rows={2} maxLength={1000} value={text}
                        placeholder={t(COPY.trips.placeholder)} onChange={(e) => setText(e.target.value)} />
                    <button type="submit" className="hotel-action-button" disabled={state.busy || !text.trim()}>
                        <i className="fas fa-route" aria-hidden="true"></i>{' '}
                        {state.busy ? t(COPY.trips.thinking) : t(COPY.trips.suggest)}
                    </button>
                </div>
            </form>
            {state.message && <p className="route-note" role="status">{state.message}</p>}
            {state.answer?.closedSkipped?.length > 0 && (
                <p className="route-note">{t(COPY.trips.closed, state.answer.closedSkipped.length)}</p>
            )}
            {state.answer?.variants?.length > 0 && (
                <div className="trip-variants">
                    {state.answer.variants.map((variant) => (
                        <article key={variant.profile} className="trip-variant">
                            <header>
                                <h3>{t(COPY.trips.profile[variant.profile])}</h3>
                                {variant.price != null && <strong>{formatMoney(variant.price)}</strong>}
                            </header>
                            <p className="route-note">
                                {t(COPY.trips.summary, variant.stops.length, variant.stops.reduce((sum, stop) => sum + stop.nights, 0),
                                    hours1(variant.maxHopHours))}
                            </p>
                            <ol className="trip-stops">
                                {variant.stops.map((stop) => (
                                    <li key={stop.seq}>
                                        <span className="route-leg-number" aria-hidden="true">{stop.seq}</span>
                                        <div>
                                            <strong>{labelCity(stop.town, locale)}</strong>{' '}
                                            <span className="route-leg-meta">
                                                {t(COPY.routes.nightsShort, stop.nights)} · {t(COPY.trips.drive, hours1(stop.hoursFromPrevious))}
                                            </span>
                                            <ul className="trip-places">
                                                {stop.places.map((place) => (
                                                    <li key={place.id}><b>{place.name[locale] || place.name.en}</b> — {place.description[locale] || place.description.en}</li>
                                                ))}
                                            </ul>
                                            {stop.events.map((item) => (
                                                <p key={item.id} className="trip-event">
                                                    <i className="fas fa-calendar-day" aria-hidden="true"></i> {t(COPY.trips.event)}: {item.title} ({item.startsOn})
                                                </p>
                                            ))}
                                        </div>
                                    </li>
                                ))}
                            </ol>
                            <p className="route-note">
                                {t(COPY.trips.back, labelCity(state.answer.finish, locale), hours1(variant.hoursToFinish))}
                            </p>
                            <p className="route-note">{t(COPY.trips.why, Math.round(variant.interestMatch * 100), interests)}</p>
                            {variant.extraNights && <p className="route-note">{t(COPY.trips.extraNights)}</p>}
                            {variant.noLodging?.length > 0 && (
                                <div className="route-notice route-notice--warn">
                                    {t(COPY.trips.noLodging, variant.noLodging.map((town) => labelCity(town, locale)).join(', '))}
                                </div>
                            )}
                            {variant.overBudget && (
                                <div className="route-notice route-notice--warn">
                                    <p>{t(COPY.trips.overBudget, formatMoney(variant.price))}</p>
                                    {variant.shorter && (
                                        <>
                                            <p>{t(COPY.trips.shorter, variant.shorter.droppedTowns.map((town) => labelCity(town, locale)).join(', '),
                                                variant.shorter.nights, formatMoney(variant.shorter.price))}</p>
                                            <button type="button" className="ghost-btn" onClick={() => open(variant.shorter.routeLink)}>
                                                {t(COPY.trips.takeShorter)}
                                            </button>
                                        </>
                                    )}
                                </div>
                            )}
                            <button type="button" className="hotel-action-button" onClick={() => open(variant.routeLink)}>
                                <i className="fas fa-map-location-dot" aria-hidden="true"></i> {t(COPY.trips.choose)}
                            </button>
                        </article>
                    ))}
                </div>
            )}
            {anyUnchecked && <p className="route-note trip-unchecked">{t(COPY.trips.unchecked)}</p>}
        </section>
    );
};

export default TripSuggestPanel;
