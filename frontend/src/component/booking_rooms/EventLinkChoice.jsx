import React, { useEffect, useState } from 'react';
import ApiService from '../../service/ApiService';
import { BlockError } from '../common/BlockState';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import { isoDay } from './StayDemandNotice';

/**
 * "I travel for an event": events this stay can be linked to (venue nearby, dates match). The event from the search or
 * chat link (?event=ID) is ticked in advance; the guest can untick it. Says whether the listing has event protection.
 */
const EventLinkChoice = ({ roomId, checkInDate, checkOutDate, preferredEventId, value, onChange }) => {
    const { t } = useUiLocale();
    const [events, setEvents] = useState([]);
    const [protectedListing, setProtectedListing] = useState(false);
    const [failed, setFailed] = useState(false);
    const [attempt, setAttempt] = useState(0);

    useEffect(() => {
        setEvents([]);
        setFailed(false);
        if (!roomId || !checkInDate || !checkOutDate || checkOutDate <= checkInDate) {
            onChange(null);
            return undefined;
        }
        let cancelled = false;
        Promise.resolve(ApiService.getLinkableEvents(roomId, isoDay(checkInDate), isoDay(checkOutDate)))
            .then((response) => {
                if (cancelled) {
                    return;
                }
                const list = response?.eventList || [];
                setEvents(list);
                setProtectedListing(Boolean(response?.data?.eventProtection));
                const preferred = list.find((event) => String(event.id) === String(preferredEventId));
                onChange(preferred ? preferred.id : null);
            })
            .catch((error) => {
                if (!cancelled) {
                    setFailed(![400, 404].includes(error.response?.status));
                    setEvents([]);
                    onChange(null);
                }
            });
        return () => {
            cancelled = true;
        };
        // onChange is a state setter from the page; re-running on it would loop
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [roomId, checkInDate, checkOutDate, preferredEventId, attempt]);

    if (failed) {
        return <BlockError title={t(COPY.common.eventsFailed)} onRetry={() => setAttempt((current) => current + 1)} />;
    }
    if (events.length === 0) {
        return null;
    }

    return (
        <fieldset className="event-link">
            <legend>{t(COPY.eventLink.title)}</legend>
            {events.map((event) => (
                <label key={event.id} className="event-link-option">
                    <input
                        type="checkbox"
                        checked={value === event.id}
                        onChange={(e) => onChange(e.target.checked ? event.id : null)}
                    />
                    {' '}{event.title} · {event.startsOn}{event.endsOn && event.endsOn !== event.startsOn ? ` – ${event.endsOn}` : ''}
                    {event.status === 'RESCHEDULED' && <span className="event-link-note"> ({t(COPY.eventLink.rescheduled)})</span>}
                </label>
            ))}
            <p className={`event-link-protection ${protectedListing ? 'is-protected' : ''}`}>
                {protectedListing ? `🛡 ${t(COPY.eventLink.protected)}` : t(COPY.eventLink.notProtected)}
            </p>
        </fieldset>
    );
};

export default EventLinkChoice;
