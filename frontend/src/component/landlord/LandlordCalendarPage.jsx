import React, { useEffect, useMemo, useState } from 'react';
import { useLocation, useNavigate, useParams } from 'react-router-dom';
import ApiService from '../../service/ApiService';
import { closeLandlordDates, openLandlordDates } from '../../service/hostCalendarApi';
import { listingProductLabel } from '../../constants/propertyKind';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import { bookingStatusLabel } from '../../service/bookingStatus';
import {
    eachIsoNight,
    exclusiveEnd,
    monthGrid,
    monthLabel,
    occupancyCaption,
    occupiedSet,
    orderedRange,
    rangeTouches,
    shiftMonth,
    STAY_BLOCK_REASONS,
    todayIso,
    toIsoDate,
    addDaysIso,
    weekContaining,
    nextClosedRange,
    WEEKDAYS
} from '../../service/hostCalendar';
import '../../styles/landlord.css';

const reasonPhrase = (reason) => {
    const match = STAY_BLOCK_REASONS.find((item) => item.value === String(reason || '').toUpperCase());
    return match || COPY.calendar.renovation;
};

const LandlordCalendarPage = () => {
    const { roomId } = useParams();
    const navigate = useNavigate();
    const location = useLocation();
    const { t, locale } = useUiLocale();
    const isAdmin = location.pathname.startsWith('/admin');
    const now = new Date();
    const [year, setYear] = useState(now.getFullYear());
    const [month, setMonth] = useState(now.getMonth() + 1);
    const [room, setRoom] = useState(null);
    const [occupiedDates, setOccupiedDates] = useState([]);
    const [blockedDates, setBlockedDates] = useState([]);
    const [blocks, setBlocks] = useState([]);
    const [stays, setStays] = useState([]);
    const [upcomingCheckIns, setUpcomingCheckIns] = useState([]);
    const [occupancyPercent, setOccupancyPercent] = useState(0);
    const [occupiedNightCount, setOccupiedNightCount] = useState(0);
    const [nightsInMonth, setNightsInMonth] = useState(0);
    const [error, setError] = useState('');
    const [loading, setLoading] = useState(true);
    const [rangeStart, setRangeStart] = useState('');
    const [rangeEnd, setRangeEnd] = useState('');
    const [hover, setHover] = useState('');
    const [reason, setReason] = useState('RENOVATION');
    const [saving, setSaving] = useState(false);
    const [reloadToken, setReloadToken] = useState(0);

    const dateLocale = locale === 'hy' ? 'hy-AM' : locale === 'ru' ? 'ru-RU' : 'en-US';

    useEffect(() => {
        let cancelled = false;
        const load = async () => {
            try {
                setLoading(true);
                const [roomResponse, calendarResponse] = await Promise.all([
                    isAdmin ? ApiService.getAdminRoom(roomId) : ApiService.getLandlordRoom(roomId),
                    isAdmin
                        ? ApiService.getAdminRoomCalendar(roomId, year, month)
                        : ApiService.getLandlordRoomCalendar(roomId, year, month)
                ]);
                if (cancelled) {
                    return;
                }
                if (roomResponse.statusCode !== 200 || !roomResponse.room) {
                    throw new Error(roomResponse.message || 'Listing not found');
                }
                if (calendarResponse.statusCode !== 200 || !calendarResponse.data) {
                    throw new Error(calendarResponse.message || 'Could not load calendar');
                }
                const calendar = calendarResponse.data;
                setRoom(roomResponse.room);
                setOccupiedDates(calendar.occupiedDates || []);
                setBlockedDates(calendar.blockedDates || []);
                setBlocks(calendar.blocks || []);
                setStays(calendar.stays || []);
                setUpcomingCheckIns(calendar.upcomingCheckIns || []);
                setOccupancyPercent(calendar.occupancyPercent ?? 0);
                setOccupiedNightCount(calendar.occupiedNightCount ?? 0);
                setNightsInMonth(calendar.nightsInMonth ?? 0);
                setError('');
            } catch (err) {
                if (!cancelled) {
                    setError(ApiService.apiErrorMessage(err, 'Could not load calendar'));
                }
            } finally {
                if (!cancelled) {
                    setLoading(false);
                }
            }
        };
        load();
        return () => {
            cancelled = true;
        };
    }, [roomId, year, month, isAdmin, reloadToken]);

    const busy = useMemo(() => occupiedSet(occupiedDates), [occupiedDates]);
    const closed = useMemo(() => occupiedSet(blockedDates), [blockedDates]);
    const cells = useMemo(() => monthGrid(year, month), [year, month]);
    const selection = useMemo(() => {
        if (!rangeStart) {
            return null;
        }
        return orderedRange(rangeStart, rangeEnd || hover || rangeStart);
    }, [rangeStart, rangeEnd, hover]);
    const selectedNights = useMemo(
        () => (selection ? eachIsoNight(selection.start, selection.end) : []),
        [selection]
    );
    const selectionTouchesBooking = selection ? rangeTouches(selection.start, selection.end, busy) : false;
    const canClose = Boolean(
        !isAdmin && selection && selectedNights.length > 0 && !selectionTouchesBooking
    );

    const goMonth = (delta) => {
        const next = shiftMonth(year, month, delta);
        setYear(next.year);
        setMonth(next.month);
        setRangeStart('');
        setRangeEnd('');
        setHover('');
    };

    const pickWeek = (which) => {
        const today = todayIso();
        const monthPrefix = toIsoDate(year, month, 1).slice(0, 7);
        const seed = today.startsWith(monthPrefix) ? today : toIsoDate(year, month, 1);
        const week = weekContaining(which === 'next' ? addDaysIso(seed, 7) : seed);
        setRangeStart(week.start);
        setRangeEnd(week.end);
        setHover(week.end);
    };

    const handleDayClick = (iso, occupied, blocked) => {
        if (isAdmin || occupied || blocked) {
            return;
        }
        const next = nextClosedRange(rangeStart, rangeEnd, iso);
        setRangeStart(next.start);
        setRangeEnd(next.end);
        setHover(next.end || next.start);
    };

    const clearSelection = () => {
        setRangeStart('');
        setRangeEnd('');
        setHover('');
    };

    const closeSelected = async () => {
        if (!canClose) {
            return;
        }
        try {
            setSaving(true);
            setError('');
            const response = await closeLandlordDates(roomId, {
                startDate: selection.start,
                endDate: exclusiveEnd(selection.end),
                reason
            });
            if (response.statusCode !== 200) {
                throw new Error(response.message || 'Could not close dates');
            }
            clearSelection();
            setReloadToken((token) => token + 1);
        } catch (err) {
            setError(ApiService.apiErrorMessage(err, 'Could not close dates'));
        } finally {
            setSaving(false);
        }
    };

    const openBlock = async (blockId) => {
        try {
            setSaving(true);
            setError('');
            const response = await openLandlordDates(roomId, blockId);
            if (response.statusCode !== 200) {
                throw new Error(response.message || 'Could not open dates');
            }
            setReloadToken((token) => token + 1);
        } catch (err) {
            setError(ApiService.apiErrorMessage(err, 'Could not open dates'));
        } finally {
            setSaving(false);
        }
    };

    const backPath = isAdmin ? '/admin/manage-rooms' : '/landlord';

    return (
        <div className="landlord-page">
            <header className="landlord-header">
                <div>
                    <h1>{t(COPY.calendar.title)}</h1>
                    <p className="landlord-subtitle">
                        {room
                            ? `${room.hotelName || listingProductLabel(room, locale)} · ${t(COPY.calendar.occupancyNote)}`
                            : t(COPY.calendar.subtitle)}
                    </p>
                </div>
                <button type="button" className="ghost-btn" onClick={() => navigate(backPath)}>
                    {isAdmin ? t(COPY.calendar.backRooms) : t(COPY.calendar.backListings)}
                </button>
            </header>

            {error && <p className="error-message">{error}</p>}

            <div className="host-calendar">
                <div className="host-calendar-nav">
                    <button type="button" className="ghost-btn" onClick={() => goMonth(-1)}>{t(COPY.calendar.previous)}</button>
                    <h2>{monthLabel(year, month, dateLocale)}</h2>
                    <button type="button" className="ghost-btn" onClick={() => goMonth(1)}>{t(COPY.calendar.next)}</button>
                </div>
                {loading && <p className="landlord-subtitle">{t(COPY.calendar.loading)}</p>}
                <div className="host-calendar-stats">
                    <div className="host-calendar-stat">
                        <span>{t(COPY.calendar.occupancy)}</span>
                        <strong>{occupancyCaption(occupancyPercent, occupiedNightCount, nightsInMonth)}</strong>
                    </div>
                    <div className="host-calendar-stat">
                        <span>{t(COPY.calendar.closed)}</span>
                        <strong>{blockedDates.length}</strong>
                    </div>
                </div>
                <div className="host-calendar-scroll">
                <div className="host-calendar-weekdays">
                    {WEEKDAYS.map((day) => (
                        <span key={day}>{day}</span>
                    ))}
                </div>
                <div className="host-calendar-grid">
                    {cells.map((day, index) => {
                        if (!day) {
                            return <span key={`empty-${index}`} className="host-calendar-cell empty" />;
                        }
                        const iso = toIsoDate(year, month, day);
                        const occupied = busy.has(iso);
                        const blocked = closed.has(iso);
                        const selected = selectedNights.includes(iso);
                        const className = [
                            'host-calendar-cell',
                            occupied ? 'occupied' : '',
                            blocked ? 'blocked' : '',
                            selected ? 'selected' : '',
                            isAdmin || occupied ? 'is-static' : 'is-pickable'
                        ].filter(Boolean).join(' ');
                        return (
                            <button
                                type="button"
                                key={iso}
                                className={className}
                                disabled={isAdmin || occupied}
                                title={occupied ? t(COPY.calendar.bookedHint) : iso}
                                onMouseEnter={() => {
                                    const pickingEnd = Boolean(rangeStart && !rangeEnd);
                                    if (!isAdmin && pickingEnd && !occupied && !blocked) {
                                        setHover(iso);
                                    }
                                }}
                                onClick={() => handleDayClick(iso, occupied, blocked)}
                            >
                                {day}
                            </button>
                        );
                    })}
                </div>
                </div>
                <p className="host-calendar-legend">
                    <span className="host-calendar-swatch" /> {t(COPY.calendar.occupied)}
                    <span className="host-calendar-swatch blocked" /> {t(COPY.calendar.closed)}
                    <span className="host-calendar-swatch selected" /> {t(COPY.calendar.selected)}
                </p>

                {!isAdmin && (
                    <section className="host-calendar-close">
                        <h3 className="host-calendar-section">{t(COPY.calendar.closeTitle)}</h3>
                        <p className="landlord-subtitle">{t(COPY.calendar.closeHint)}</p>
                        <div className="host-calendar-close-row">
                            <label>
                                {t(COPY.calendar.reason)}
                                <select value={reason} onChange={(event) => setReason(event.target.value)}>
                                    {STAY_BLOCK_REASONS.map((option) => (
                                        <option key={option.value} value={option.value}>{t(option)}</option>
                                    ))}
                                </select>
                            </label>
                            <button type="button" className="ghost-btn" onClick={() => pickWeek('this')}>
                                {t(COPY.calendar.thisWeek)}
                            </button>
                            <button type="button" className="ghost-btn" onClick={() => pickWeek('next')}>
                                {t(COPY.calendar.nextWeek)}
                            </button>
                        </div>
                        <p className="landlord-subtitle">
                            {selection
                                ? `${selection.start} → ${exclusiveEnd(selection.end)} · ${selectedNights.length}`
                                : t(COPY.calendar.pickHint)}
                            {selectionTouchesBooking ? ` · ${t(COPY.calendar.bookedHint)}` : ''}
                        </p>
                        <div className="host-calendar-close-row">
                            <button
                                type="button"
                                className="landlord-primary-btn"
                                disabled={!canClose || saving}
                                onClick={closeSelected}
                            >
                                {t(COPY.calendar.closeAction)}
                            </button>
                            <button type="button" className="ghost-btn" onClick={clearSelection}>
                                {t(COPY.calendar.clear)}
                            </button>
                        </div>
                    </section>
                )}

                <h3 className="host-calendar-section">{t(COPY.calendar.closedList)}</h3>
                {blocks.length > 0 ? (
                    <ul className="host-calendar-stays">
                        {blocks.map((block) => (
                            <li key={block.id || `${block.startDate}-${block.endDate}`}>
                                {block.startDate} → {block.endDate}
                                {` · ${t(reasonPhrase(block.reason))}`}
                                {block.nightCount ? ` · ${block.nightCount}` : ''}
                                {!isAdmin && (
                                    <>
                                        {' '}
                                        <button
                                            type="button"
                                            className="host-calendar-open"
                                            disabled={saving}
                                            onClick={() => openBlock(block.id)}
                                        >
                                            {t(COPY.calendar.openAction)}
                                        </button>
                                    </>
                                )}
                            </li>
                        ))}
                    </ul>
                ) : (
                    <p className="landlord-subtitle">{t(COPY.calendar.emptyClosed)}</p>
                )}

                <h3 className="host-calendar-section">{t(COPY.calendar.upcoming)}</h3>
                {upcomingCheckIns.length > 0 ? (
                    <ul className="host-calendar-stays">
                        {upcomingCheckIns.map((stay) => (
                            <li key={`${stay.bookingConfirmationCode || 'stay'}-${stay.checkInDate}`}>
                                {stay.checkInDate} → {stay.checkOutDate}
                                {stay.bookingConfirmationCode ? ` · ${stay.bookingConfirmationCode}` : ''}
                                {' · '}
                                {bookingStatusLabel(stay.status, locale)}
                            </li>
                        ))}
                    </ul>
                ) : (
                    <p className="landlord-subtitle">{t(COPY.calendar.noUpcoming)}</p>
                )}
                {stays.length > 0 && (
                    <>
                        <h3 className="host-calendar-section">{t(COPY.calendar.monthStays)}</h3>
                        <ul className="host-calendar-stays">
                            {stays.map((stay) => (
                                <li key={`${stay.checkInDate}-${stay.checkOutDate}-${stay.status}`}>
                                    {stay.checkInDate} → {stay.checkOutDate} · {bookingStatusLabel(stay.status, locale)}
                                </li>
                            ))}
                        </ul>
                    </>
                )}
            </div>
        </div>
    );
};

export default LandlordCalendarPage;
