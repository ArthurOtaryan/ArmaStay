import React, { useEffect, useMemo, useRef, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import ApiService from '../../service/ApiService';
import { COPY } from '../../constants/uiCopy';
import { TOWNS_ABROAD, labelCity } from '../../constants/geoLabels';
import { useUiLocale } from '../../context/UiLocaleContext';
import { useMoney } from '../../context/FxRatesContext';
import RouteMap from './RouteMap';
import RouteCheckout from './RouteCheckout';
import { draftToForm, formToQuery, inTown, loopPoints, queryToForm, TOWN_CENTERS } from './routeQuery';
import TripSuggestPanel from './TripSuggestPanel';
import { fetchRoadPath } from './roadPath';
import '../../styles/routes.css';

const MAX_STOPS = 6;
const MIN_STOPS = 2;
const DEFAULT_TOWNS = ['Yerevan', 'Dilijan', 'Sevan', 'Gyumri', 'Goris', 'Jermuk', 'Tsaghkadzor'];

/** yyyy-mm-dd of today + days, local time. */
export function isoDay(days, now = new Date()) {
    const day = new Date(now.getFullYear(), now.getMonth(), now.getDate() + days);
    const pad = (n) => String(n).padStart(2, '0');
    return `${day.getFullYear()}-${pad(day.getMonth() + 1)}-${pad(day.getDate())}`;
}

export function addDays(iso, days) {
    const [y, m, d] = iso.split('-').map(Number);
    return isoDay(0, new Date(y, m - 1, d + days));
}

/** Route request as the backend expects it (RouteRequest). */
export function toRequest(form) {
    return {
        startDate: form.startDate,
        adults: Number(form.adults),
        children: Number(form.children) || 0,
        legs: form.legs.map((leg) => ({ place: leg.place || null, nights: Number(leg.nights) })),
        budgetTotalMax: form.budget ? Number(form.budget) : null,
        preferences: form.kind ? { propertyKind: form.kind, minRating: null } : null,
    };
}

const initialForm = () => ({
    startDate: isoDay(14),
    adults: 2,
    children: 0,
    budget: '',
    kind: '',
    legs: [
        { id: 1, place: 'Yerevan', nights: 2 },
        { id: 2, place: 'Dilijan', nights: 2 },
        { id: 3, place: 'Sevan', nights: 1 },
    ],
});

const RoutePlannerPage = () => {
    const { t, locale } = useUiLocale();
    const { formatMoney } = useMoney();
    const location = useLocation();
    const navigate = useNavigate();
    const fromLink = useRef(queryToForm(location.search, initialForm()));
    const [form, setForm] = useState(() => fromLink.current || initialForm());
    const [text, setText] = useState('');
    const [parse, setParse] = useState({ busy: false, message: '', questions: [] });
    const [road, setRoad] = useState(null);
    const [booking, setBooking] = useState(null); // {phase: holding|held|failed|booked, route?, message?}
    const [demoTools, setDemoTools] = useState(false);
    const [takeMiddle, setTakeMiddle] = useState(false);
    const [towns, setTowns] = useState(DEFAULT_TOWNS);
    const [plan, setPlan] = useState(null);
    const [chosen, setChosen] = useState(0);
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState('');

    useEffect(() => {
        let alive = true;
        ApiService.getCities()
            .then((list) => {
                if (alive && list.length) {
                    setTowns([...new Set(list.filter((town) => !TOWNS_ABROAD.includes(town)))].sort((a, b) => labelCity(a, locale).localeCompare(labelCity(b, locale))));
                }
            })
            .catch(() => {});
        return () => {
            alive = false;
        };
    }, [locale]);

    const totalNights = form.legs.reduce((sum, leg) => sum + Number(leg.nights || 0), 0);
    const lastDay = form.startDate ? addDays(form.startDate, totalNights) : '';

    const updateLeg = (index, patch) => setForm((current) => ({
        ...current,
        legs: current.legs.map((leg, i) => (i === index ? { ...leg, ...patch } : leg)),
    }));
    const moveLeg = (index, delta) => setForm((current) => {
        const legs = [...current.legs];
        const target = index + delta;
        if (target < 0 || target >= legs.length) {
            return current;
        }
        [legs[index], legs[target]] = [legs[target], legs[index]];
        return { ...current, legs };
    });
    const removeLeg = (index) => setForm((current) => ({ ...current, legs: current.legs.filter((_, i) => i !== index) }));
    const addLeg = () => setForm((current) => ({
        ...current,
        legs: [...current.legs, { id: Date.now(), place: '', nights: 1 }],
    }));

    const runPlan = async (nextForm = form) => {
        setBusy(true);
        setError('');
        setBooking(null);
        try {
            const response = await ApiService.planRoute(toRequest(nextForm));
            setPlan(response.data || null);
            setChosen(0);
        } catch (requestError) {
            const data = requestError.response?.data?.data;
            if (data?.problems?.length) {
                setPlan(data);
            } else {
                setPlan(null);
                setError(t(COPY.routes.failed));
            }
        } finally {
            setBusy(false);
        }
    };

    const submit = (event) => {
        event.preventDefault();
        runPlan();
    };

    const replaceTown = (seq, town) => {
        const next = { ...form, legs: form.legs.map((leg, i) => (i === seq - 1 ? { ...leg, place: town } : leg)) };
        setForm(next);
        runPlan(next);
    };
    const shiftStart = (days) => {
        const next = { ...form, startDate: addDays(form.startDate, days) };
        setForm(next);
        runPlan(next);
    };

    const variant = plan?.variants?.[chosen] || null;

    // Dev only: the rollback scene ("another guest takes the middle stop"); production answers false.
    useEffect(() => {
        let alive = true;
        ApiService.getRouteDemo()
            .then((response) => alive && setDemoTools(Boolean(response?.data?.takeMiddle)))
            .catch(() => {});
        return () => {
            alive = false;
        };
    }, []);

    // A link from the chat (/route?legs=…) or back from sign-in: plan it straight away.
    useEffect(() => {
        if (fromLink.current) {
            runPlan(fromLink.current);
        }
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, []);

    // Road line between the stops (OSRM); straight dashed lines while it loads or if it is unavailable.
    useEffect(() => {
        setRoad(null);
        if (!variant) {
            return undefined;
        }
        let alive = true;
        fetchRoadPath(loopPoints(variant.legs, form.from, form.to)).then((result) => {
            if (alive) {
                setRoad(result);
            }
        });
        return () => {
            alive = false;
        };
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [variant, form.from, form.to]);

    // Start and finish of a suggested trip (a loop from Yerevan): drawn on the map, drives to and from them listed.
    const endpoints = useMemo(() => [form.from, form.to].map((town) => (town && TOWN_CENTERS[town]
        ? { point: TOWN_CENTERS[town], label: labelCity(town, locale) } : null)), [form.from, form.to, locale]);
    const fromOffset = endpoints[0] ? 1 : 0;

    const chooseTrip = (next, search) => {
        setForm(next);
        navigate(`/route${search}`, { replace: true });
        runPlan(next);
    };

    const readText = async (event) => {
        event.preventDefault();
        if (!text.trim()) {
            return;
        }
        if (!ApiService.isAuthenticated()) {
            setParse({ busy: false, message: t(COPY.routes.parseNeedsLogin), questions: [] });
            return;
        }
        setParse({ busy: true, message: '', questions: [] });
        try {
            const response = await ApiService.parseRoute(text.trim());
            const next = draftToForm(response.data?.request, form);
            setForm(next);
            const questions = response.data?.questions || [];
            setParse({ busy: false, message: t(COPY.routes.parsed), questions });
            if (questions.length === 0) {
                runPlan(next);
            }
        } catch (parseError) {
            const status = parseError.response?.status;
            const message = status === 400 ? parseError.response?.data?.message : t(COPY.routes.parseUnavailable);
            setParse({ busy: false, message: message || t(COPY.routes.parseUnavailable), questions: [] });
        }
    };

    const questionText = (code) => {
        if (code.startsWith('unknown_place:')) {
            return t(COPY.routes.unknownPlace, code.slice('unknown_place:'.length));
        }
        const known = COPY.routes.problem[code];
        return known ? t(known) : t(COPY.routes.problem.generic);
    };

    const bookAll = async () => {
        if (!variant) {
            return;
        }
        if (!ApiService.isAuthenticated()) {
            navigate('/login', { state: { from: { pathname: '/route', search: formToQuery(form) } } });
            return;
        }
        setBooking({ phase: 'holding' });
        try {
            const response = await ApiService.bookRoute(toRequest(form), variant.legs.map((leg) => leg.roomId),
                demoTools && takeMiddle);
            setBooking({ phase: 'held', route: response.data });
        } catch (bookError) {
            const route = bookError.response?.data?.data;
            const failed = route?.legs?.find((leg) => leg.seq === route.failedLegSeq);
            const chosen = failed && variant.legs.find((leg) => leg.seq === failed.seq);
            const message = failed
                ? t(COPY.routes.failedLeg, chosen?.propertyKind === 'HOUSE',
                    inTown(failed.place, labelCity(failed.place, locale), locale))
                : (route ? t(COPY.routes.failedRoute) : (bookError.response?.data?.message || t(COPY.routes.failedRoute)));
            setBooking({ phase: 'failed', route, message });
        } finally {
            setTakeMiddle(false);
        }
    };

    const driveText = (seq) => {
        const leg = road?.legs?.[seq - 2 + fromOffset];
        if (!leg) {
            return null;
        }
        return t(COPY.routes.drive, t(COPY.routes.hours, Math.floor(leg.minutes / 60), leg.minutes % 60), leg.km);
    };
    const problems = useMemo(() => (plan?.problems || []).map((code) => {
        const known = COPY.routes.problem[code];
        return known ? t(known) : t(COPY.routes.problem.generic);
    }), [plan, t]);

    return (
        <div className="route-page">
            <header className="route-head">
                <h1>{t(COPY.routes.title)}</h1>
                <p>{t(COPY.routes.lead)}</p>
                {ApiService.isAuthenticated() && (
                    <Link to="/my-routes" className="route-head-link">{t(COPY.routes.myRoutes)}</Link>
                )}
            </header>

            <TripSuggestPanel baseForm={form} onChoose={chooseTrip} />

            <form className="route-describe" onSubmit={readText}>
                <label htmlFor="route-describe-text">{t(COPY.routes.describe)}</label>
                <div className="route-describe-row">
                    <textarea id="route-describe-text" rows={2} maxLength={1000} value={text}
                        placeholder={t(COPY.routes.describePlaceholder)} onChange={(e) => setText(e.target.value)} />
                    <button type="submit" className="ghost-btn" disabled={parse.busy || !text.trim()}>
                        <i className="fas fa-wand-magic-sparkles" aria-hidden="true"></i>{' '}
                        {parse.busy ? t(COPY.routes.reading) : t(COPY.routes.fillForm)}
                    </button>
                </div>
                {parse.message && <p className="route-note" role="status">{parse.message}</p>}
                {parse.questions.length > 0 && (
                    <ul className="route-questions">
                        {parse.questions.map((code) => <li key={code}>{questionText(code)}</li>)}
                    </ul>
                )}
            </form>

            <form className="route-form" onSubmit={submit}>
                <div className="route-stops">
                    <h2>{t(COPY.routes.stops)}</h2>
                    <ol className="route-stop-list">
                        {form.legs.map((leg, index) => (
                            <li key={leg.id} className="route-stop">
                                <span className="route-stop-number" aria-hidden="true">{index + 1}</span>
                                <label className="route-stop-town">
                                    <span className="sr-only">{t(COPY.routes.town)}</span>
                                    <select value={leg.place} onChange={(e) => updateLeg(index, { place: e.target.value })}
                                        aria-label={`${t(COPY.routes.town)} ${index + 1}`}>
                                        <option value="">{t(COPY.routes.chooseTown)}</option>
                                        {towns.map((town) => (
                                            <option key={town} value={town}>{labelCity(town, locale)}</option>
                                        ))}
                                    </select>
                                </label>
                                <div className="route-nights" role="group" aria-label={t(COPY.routes.nights)}>
                                    <button type="button" className="route-icon-btn" aria-label={t(COPY.routes.fewerNights)}
                                        disabled={leg.nights <= 1} onClick={() => updateLeg(index, { nights: leg.nights - 1 })}>−</button>
                                    <span className="route-nights-value">{t(COPY.routes.nightsShort, leg.nights)}</span>
                                    <button type="button" className="route-icon-btn" aria-label={t(COPY.routes.moreNights)}
                                        disabled={leg.nights >= 7} onClick={() => updateLeg(index, { nights: leg.nights + 1 })}>+</button>
                                </div>
                                <div className="route-stop-tools">
                                    <button type="button" className="route-icon-btn" aria-label={t(COPY.routes.moveUp)}
                                        disabled={index === 0} onClick={() => moveLeg(index, -1)}>
                                        <i className="fas fa-arrow-up" aria-hidden="true"></i>
                                    </button>
                                    <button type="button" className="route-icon-btn" aria-label={t(COPY.routes.moveDown)}
                                        disabled={index === form.legs.length - 1} onClick={() => moveLeg(index, 1)}>
                                        <i className="fas fa-arrow-down" aria-hidden="true"></i>
                                    </button>
                                    <button type="button" className="route-icon-btn" aria-label={t(COPY.routes.removeStop)}
                                        disabled={form.legs.length <= MIN_STOPS} onClick={() => removeLeg(index)}>
                                        <i className="fas fa-times" aria-hidden="true"></i>
                                    </button>
                                </div>
                            </li>
                        ))}
                    </ol>
                    {form.legs.length < MAX_STOPS && (
                        <button type="button" className="ghost-btn route-add" onClick={addLeg}>
                            <i className="fas fa-plus" aria-hidden="true"></i> {t(COPY.routes.addStop)}
                        </button>
                    )}
                </div>

                <div className="route-trip">
                    <label>
                        <span>{t(COPY.routes.start)}</span>
                        <input type="date" value={form.startDate} min={isoDay(0)}
                            onChange={(e) => setForm({ ...form, startDate: e.target.value })} />
                    </label>
                    <label>
                        <span>{t(COPY.routes.adults)}</span>
                        <input type="number" min="1" max="16" value={form.adults}
                            onChange={(e) => setForm({ ...form, adults: e.target.value })} />
                    </label>
                    <label>
                        <span>{t(COPY.routes.children)}</span>
                        <input type="number" min="0" max="10" value={form.children}
                            onChange={(e) => setForm({ ...form, children: e.target.value })} />
                    </label>
                    <label>
                        <span>{t(COPY.routes.budget)}</span>
                        <input type="number" min="1" placeholder={t(COPY.routes.budgetHint)} value={form.budget}
                            onChange={(e) => setForm({ ...form, budget: e.target.value })} />
                    </label>
                    <label>
                        <span>{t(COPY.routes.kind)}</span>
                        <select value={form.kind} onChange={(e) => setForm({ ...form, kind: e.target.value })}>
                            <option value="">{t(COPY.routes.kindAny)}</option>
                            <option value="HOTEL">{t(COPY.routes.kindHotel)}</option>
                            <option value="HOUSE">{t(COPY.routes.kindHouse)}</option>
                        </select>
                    </label>
                    <p className="route-trip-summary">
                        {form.startDate && t(COPY.routes.tripSummary, form.legs.length, totalNights, form.startDate, lastDay)}
                    </p>
                    <button type="submit" className="hotel-action-button route-submit" disabled={busy}>
                        {busy ? t(COPY.routes.planning) : t(COPY.routes.plan)}
                    </button>
                </div>
            </form>

            {error && <p className="error-message" role="alert">{error}</p>}
            {problems.length > 0 && (
                <div className="route-notice route-notice--warn" role="alert">
                    {problems.map((text) => <p key={text}>{text}</p>)}
                </div>
            )}

            {plan?.missing?.length > 0 && (
                <section className="route-missing">
                    {plan.missing.map((leg) => (
                        <div key={leg.seq} className="route-notice route-notice--warn">
                            <p><strong>{t(COPY.routes.missingTitle, leg.seq, labelCity(leg.place, locale))}</strong></p>
                            <div className="route-suggestions">
                                {leg.nearbyTowns.map((town) => (
                                    <button key={town} type="button" className="ghost-btn" onClick={() => replaceTown(leg.seq, town)}>
                                        {t(COPY.routes.tryTown, labelCity(town, locale))}
                                    </button>
                                ))}
                                {leg.shiftDays.map((days) => (
                                    <button key={days} type="button" className="ghost-btn" onClick={() => shiftStart(days)}>
                                        {t(COPY.routes.shift, days)}
                                    </button>
                                ))}
                            </div>
                            {leg.nearbyTowns.length === 0 && leg.shiftDays.length === 0 && <p>{t(COPY.routes.noSuggestion)}</p>}
                        </div>
                    ))}
                </section>
            )}

            {variant && (
                <section className="route-result">
                    {plan.overBudget && <div className="route-notice route-notice--warn">{t(COPY.routes.overBudget)}</div>}
                    <div className="route-variants" role="tablist">
                        {plan.variants.map((item, index) => (
                            <button key={item.rank} type="button" role="tab" aria-selected={index === chosen}
                                className={`route-variant-tab${index === chosen ? ' is-active' : ''}`}
                                onClick={() => setChosen(index)}>
                                <span>{t(COPY.routes.variant, item.rank)}</span>
                                <strong>{formatMoney(item.totalPrice)}</strong>
                            </button>
                        ))}
                    </div>

                    <div className="route-result-grid">
                        <RouteMap legs={variant.legs} path={road?.path} endpoints={endpoints} renderPopup={(leg) => (
                            <div className="route-popup">
                                <strong>{leg.seq}. {leg.title}</strong>
                                <span>{labelCity(leg.place, locale)} · {leg.checkIn} → {leg.checkOut}</span>
                                <Link to={`/room-details-book/${leg.roomId}`}>{t(COPY.routes.open)}</Link>
                            </div>
                        )} />

                        <div className="route-side">
                            <ol className="route-legs">
                                {variant.legs.map((leg) => (
                                    <React.Fragment key={leg.seq}>
                                    {driveText(leg.seq) && <li className="route-drive" aria-label={driveText(leg.seq)}>
                                        <i className="fas fa-car-side" aria-hidden="true"></i> {driveText(leg.seq)}</li>}
                                    <li className="route-leg">
                                        <span className="route-leg-number" aria-hidden="true">{leg.seq}</span>
                                        {leg.photoUrl && <img className="route-leg-photo" src={leg.photoUrl} alt="" loading="lazy" />}
                                        <div className="route-leg-body">
                                            <Link to={`/room-details-book/${leg.roomId}`} className="route-leg-title">{leg.title}</Link>
                                            <span className="route-leg-meta">
                                                {labelCity(leg.place, locale)} · {leg.checkIn} → {leg.checkOut} · {t(COPY.routes.nightsShort, leg.nights)}
                                            </span>
                                            <span className="route-leg-meta">
                                                {leg.rating ? <><i className="fas fa-star" aria-hidden="true"></i> {leg.rating.toFixed(1)}</> : t(COPY.routes.noRating)}
                                                {leg.kmFromPrevious != null && <> · {t(COPY.routes.fromPrevious, Math.round(leg.kmFromPrevious))}</>}
                                            </span>
                                        </div>
                                        <strong className="route-leg-price">{formatMoney(leg.price)}</strong>
                                    </li>
                                    </React.Fragment>
                                ))}
                                {endpoints[1] && driveText(variant.legs.length + 1) && (
                                    <li className="route-drive" aria-label={driveText(variant.legs.length + 1)}>
                                        <i className="fas fa-house" aria-hidden="true"></i> {endpoints[1].label}: {driveText(variant.legs.length + 1)}
                                    </li>
                                )}
                            </ol>

                            <div className="route-total">
                                <div><span>{t(COPY.routes.total)}</span><strong>{formatMoney(variant.totalPrice)}</strong></div>
                                <div><span>{t(COPY.routes.averageRating)}</span>
                                    <strong>{variant.averageRating ? variant.averageRating.toFixed(1) : t(COPY.routes.noRating)}</strong></div>
                                <div><span>{t(COPY.routes.detours)}</span><strong>{t(COPY.routes.km, Math.round(variant.extraKm))}</strong></div>
                            </div>

                            <div className="route-why">
                                <h3>{t(COPY.routes.why)}</h3>
                                <ul>
                                    {variant.reasons.map((code) => (
                                        COPY.routes.reason[code] ? <li key={code}>{t(COPY.routes.reason[code])}</li> : null
                                    ))}
                                </ul>
                            </div>
                            {road && <p className="route-note">{t(COPY.routes.roadsHint)}</p>}

                            <div className="route-book">
                                {(!booking || booking.phase === 'holding') && (
                                    <>
                                        <button type="button" className="hotel-action-button route-book-btn"
                                            disabled={booking?.phase === 'holding'} onClick={bookAll}>
                                            {booking?.phase === 'holding' ? t(COPY.routes.holding)
                                                : ApiService.isAuthenticated() ? t(COPY.routes.bookAll) : t(COPY.routes.signInToBook)}
                                        </button>
                                        <p className="route-note">{t(COPY.routes.bookAllHint)}</p>
                                        {demoTools && ApiService.isAuthenticated() && variant.legs.length >= 2 && (
                                            <label className="route-demo-toggle">
                                                <input type="checkbox" checked={takeMiddle}
                                                    onChange={(e) => setTakeMiddle(e.target.checked)} />
                                                <span>{t(COPY.routes.demoTakeMiddle)}</span>
                                            </label>
                                        )}
                                    </>
                                )}
                                {booking?.phase === 'held' && booking.route && (
                                    <RouteCheckout route={booking.route}
                                        onBooked={(route) => setBooking({ phase: 'booked', route })}
                                        onFailed={(message) => setBooking({ phase: 'failed', message })} />
                                )}
                                {booking?.phase === 'failed' && (
                                    <div className="route-notice route-notice--warn route-failed" role="alert">
                                        <p><strong>{booking.message}</strong></p>
                                        {booking.route?.legs?.length > 0 && (
                                            <ul className="route-failed-legs">
                                                {booking.route.legs.map((leg) => (
                                                    <li key={leg.seq} className={leg.seq === booking.route.failedLegSeq ? 'is-taken' : 'is-released'}>
                                                        <i className={`fas ${leg.seq === booking.route.failedLegSeq ? 'fa-ban' : 'fa-unlock'}`} aria-hidden="true"></i>{' '}
                                                        {leg.seq}. {labelCity(leg.place, locale)} — {leg.title}:{' '}
                                                        {leg.seq === booking.route.failedLegSeq ? t(COPY.routes.legTaken) : t(COPY.routes.legReleased)}
                                                    </li>
                                                ))}
                                            </ul>
                                        )}
                                        <button type="button" className="hotel-action-button" onClick={() => runPlan(form)}>
                                            <i className="fas fa-rotate" aria-hidden="true"></i> {t(COPY.routes.replan)}
                                        </button>
                                    </div>
                                )}
                                {booking?.phase === 'booked' && booking.route && (
                                    <div className="route-notice route-booked" role="status">
                                        <p><strong><i className="fas fa-circle-check" aria-hidden="true"></i> {t(COPY.routes.bookedTitle)}</strong></p>
                                        <p>{t(COPY.routes.bookedLead)}</p>
                                        <ul>
                                            {booking.route.legs.map((leg) => (
                                                <li key={leg.seq}>{leg.seq}. {leg.title} — <code>{leg.bookingCode}</code></li>
                                            ))}
                                        </ul>
                                        <Link to="/my-routes">{t(COPY.routes.myRoutes)}</Link>
                                    </div>
                                )}
                            </div>
                        </div>
                    </div>
                </section>
            )}
        </div>
    );
};

export default RoutePlannerPage;
