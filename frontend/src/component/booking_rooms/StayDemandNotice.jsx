import React, { useEffect, useState } from 'react';
import ApiService from '../../service/ApiService';
import { safeHref } from '../../service/safeUrl';
import { COPY } from '../../constants/uiCopy';
import { labelCity } from '../../constants/geoLabels';
import { useUiLocale } from '../../context/UiLocaleContext';

/** Local calendar date as YYYY-MM-DD (toISOString would shift it to UTC). */
export function isoDay(date) {
    const month = String(date.getMonth() + 1).padStart(2, '0');
    const day = String(date.getDate()).padStart(2, '0');
    return `${date.getFullYear()}-${month}-${day}`;
}

function eventsOf(nights) {
    const seen = new Set();
    const events = [];
    nights.forEach((night) => night.events.forEach((event) => {
        if (!seen.has(event.id)) {
            seen.add(event.id);
            events.push(event);
        }
    }));
    return events;
}

/**
 * Quiet notice under the date picker. Shown only when an approved event nearby raises demand on the
 * chosen nights; otherwise nothing is rendered (no invented urgency).
 */
const StayDemandNotice = ({ roomId, checkInDate, checkOutDate }) => {
    const { locale, t } = useUiLocale();
    const [demand, setDemand] = useState(null);

    useEffect(() => {
        setDemand(null);
        if (!roomId || !checkInDate || !checkOutDate || checkOutDate <= checkInDate) {
            return undefined;
        }
        let cancelled = false;
        ApiService.getRoomDemand(roomId, isoDay(checkInDate), isoDay(checkOutDate))
            .then((response) => {
                if (!cancelled) {
                    setDemand(response?.data || null);
                }
            })
            .catch(() => {
                if (!cancelled) {
                    setDemand(null);
                }
            });
        return () => {
            cancelled = true;
        };
    }, [roomId, checkInDate, checkOutDate]);

    const nights = demand?.nights || [];
    if (nights.length === 0) {
        return null;
    }
    const events = eventsOf(nights);
    const city = labelCity(events[0]?.city, locale);
    const described = events
        .map((event) => `${event.title} (${event.startsOn}${event.venueName ? `, ${event.venueName}` : ''})`)
        .join('; ');
    // "Less demand" must not offer dates that still include an event night.
    const calmer = (demand.calmerDates || []).filter((stay) => !stay.level || stay.level === 'NONE');

    return (
        <div className={`stay-demand stay-demand-${String(demand.level).toLowerCase()}`} role="note">
            <p className="stay-demand-main">
                <i className="fas fa-calendar-day" aria-hidden="true"></i>{' '}
                {t(COPY.demand.onTheseDates, city, described)}
            </p>
            {events.some((event) => event.sourceUrl) && (
                <p className="stay-demand-source">
                    {t(COPY.events.source)}:{' '}
                    {events.filter((event) => event.sourceUrl).map((event, index) => (
                        <React.Fragment key={event.id}>
                            {index > 0 && ', '}
                            <a href={safeHref(event.sourceUrl)} target="_blank" rel="noopener noreferrer">{event.title}</a>
                        </React.Fragment>
                    ))}
                </p>
            )}
            {calmer.length > 0 && (
                <p className="stay-demand-calmer">
                    {t(COPY.demand.calmer)}{' '}
                    {calmer.map((stay) => `${stay.checkIn} – ${stay.checkOut}`).join(', ')}
                </p>
            )}
        </div>
    );
};

export default StayDemandNotice;
