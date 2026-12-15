import React, { useState } from 'react';
import ApiService from '../../service/ApiService';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';

const errorText = (error) => error.response?.data?.message || error.message;

/**
 * Admin: cancel or reschedule an approved event (EVP-6). Before confirming, the admin sees how many upcoming bookings
 * are linked to it and how many are protected; a reason is required. Bookings react after the change is saved.
 */
const EventStatusActions = ({ event, onDone, onError }) => {
    const { t } = useUiLocale();
    const [mode, setMode] = useState(null);
    const [impact, setImpact] = useState(null);
    const [reason, setReason] = useState('');
    const [startsOn, setStartsOn] = useState('');
    const [endsOn, setEndsOn] = useState('');
    const [busy, setBusy] = useState(false);

    const open = async (next) => {
        setMode(next);
        setReason('');
        setImpact(null);
        try {
            const response = await ApiService.getEventProtectionImpact(event.id);
            setImpact(response?.data || null);
        } catch (error) {
            setImpact(null);
        }
    };

    const confirm = async () => {
        setBusy(true);
        try {
            if (mode === 'cancel') {
                await ApiService.cancelEvent(event.id, reason);
            } else {
                await ApiService.rescheduleEvent(event.id, startsOn, endsOn || startsOn, reason);
            }
            setMode(null);
            onDone(t(mode === 'cancel' ? COPY.events.cancelledNotice : COPY.events.rescheduledNotice));
        } catch (error) {
            onError(errorText(error));
        } finally {
            setBusy(false);
        }
    };

    if (event.status !== 'APPROVED' && event.status !== 'RESCHEDULED') {
        return null;
    }

    return (
        <div className="event-status-actions">
            {!mode && (
                <>
                    <button type="button" className="events-secondary" onClick={() => open('reschedule')}>{t(COPY.events.reschedule)}</button>
                    <button type="button" className="events-danger" onClick={() => open('cancel')}>{t(COPY.events.cancelEvent)}</button>
                </>
            )}
            {mode && (
                <div className="event-status-form">
                    <p className="event-status-impact">
                        {impact
                            ? t(COPY.events.impact, impact.bookings, impact.protected, impact.unprotected)
                            : t(COPY.common.loading)}
                    </p>
                    {mode === 'reschedule' && (
                        <div className="event-status-dates">
                            <label>{t(COPY.events.newStart)} <input type="date" value={startsOn} onChange={(e) => setStartsOn(e.target.value)} /></label>
                            <label>{t(COPY.events.newEnd)} <input type="date" value={endsOn} min={startsOn} onChange={(e) => setEndsOn(e.target.value)} /></label>
                        </div>
                    )}
                    <input
                        type="text"
                        value={reason}
                        placeholder={t(COPY.events.reasonRequired)}
                        aria-label={t(COPY.events.reasonRequired)}
                        onChange={(e) => setReason(e.target.value)}
                    />
                    <div className="event-status-buttons">
                        <button
                            type="button"
                            className={mode === 'cancel' ? 'events-danger' : 'hotel-action-button'}
                            disabled={busy || !reason.trim() || (mode === 'reschedule' && !startsOn)}
                            onClick={confirm}
                        >
                            {t(mode === 'cancel' ? COPY.events.confirmCancel : COPY.events.confirmReschedule)}
                        </button>
                        <button type="button" className="events-secondary" onClick={() => setMode(null)}>{t(COPY.events.back)}</button>
                    </div>
                </div>
            )}
        </div>
    );
};

export default EventStatusActions;
