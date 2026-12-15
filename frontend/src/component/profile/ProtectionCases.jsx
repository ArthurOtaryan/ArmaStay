import React, { useCallback, useEffect, useState } from 'react';
import ApiService from '../../service/ApiService';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import { useMoney } from '../../context/FxRatesContext';

/** Whole days from today (local) to a YYYY-MM-DD date; 0 when it is today or past. */
export function daysLeft(isoDate, now = new Date()) {
    if (!isoDate) {
        return 0;
    }
    const [year, month, day] = isoDate.split('-').map(Number);
    const target = new Date(year, month - 1, day);
    const today = new Date(now.getFullYear(), now.getMonth(), now.getDate());
    return Math.max(0, Math.round((target - today) / 86400000));
}

/**
 * Event protection cases (EVP-6). Guest: the cancelled or moved event, the choices offered (refund / keep / move) and
 * the days left to decide. Host: the same cases read-only, so the host knows what happens to the stay.
 */
const ProtectionCases = ({ host = false }) => {
    const { t } = useUiLocale();
    const { formatMoney } = useMoney();
    const [cases, setCases] = useState([]);
    const [busy, setBusy] = useState(null);
    const [message, setMessage] = useState('');

    const load = useCallback(async () => {
        try {
            const response = host ? await ApiService.getHostProtectionCases() : await ApiService.getMyProtectionCases();
            setCases(response?.data || []);
        } catch (error) {
            setCases([]);
        }
    }, [host]);

    useEffect(() => {
        load();
    }, [load]);

    const choose = async (caseId, choice) => {
        setBusy(caseId);
        setMessage('');
        try {
            await ApiService.chooseProtection(caseId, choice);
            setMessage(t(COPY.protection.done));
        } catch (error) {
            const status = error.response?.status;
            setMessage(status === 409 ? t(COPY.protection.datesTaken)
                : status === 502 ? t(COPY.protection.retryLater) : t(COPY.protection.failed));
        } finally {
            setBusy(null);
            await load();
        }
    };

    if (cases.length === 0) {
        return null;
    }

    return (
        <section className="bookings-section protection-cases">
            <h2>🛡 {t(host ? COPY.protection.hostTitle : COPY.protection.title)}</h2>
            {message && <p className="protection-message" role="status">{message}</p>}
            {cases.map((item) => {
                const open = item.status === 'OFFERED';
                const left = daysLeft(item.decideBy);
                return (
                    <article key={item.id} className={`protection-case protection-case-${String(item.status).toLowerCase()}`}>
                        <p className="protection-case-title">
                            <strong>{item.bookingCode}</strong> · {item.eventTitle}
                        </p>
                        <p>
                            {item.kind === 'CANCELLED' && t(COPY.protection.cancelled)}
                            {item.kind !== 'CANCELLED' && (open
                                ? t(COPY.protection.rescheduled, item.eventStartsOn, item.newCheckIn, item.newCheckOut)
                                : t(COPY.protection.movedTo, item.eventStartsOn))}
                        </p>
                        {open && !host && (
                            <>
                                <div className="protection-actions">
                                    {(item.options || []).map((option) => (
                                        <button
                                            key={option}
                                            type="button"
                                            className={option === 'REFUND' ? 'ghost-btn' : 'landlord-primary-btn'}
                                            disabled={busy === item.id}
                                            onClick={() => choose(item.id, option)}
                                        >
                                            {option === 'MOVE'
                                                ? t(COPY.protection.move, item.newCheckIn, item.newCheckOut)
                                                : t(COPY.protection[option.toLowerCase()])}
                                        </button>
                                    ))}
                                </div>
                                <p className="protection-deadline">
                                    ⏳ {left > 0 ? t(COPY.protection.daysLeft, left, item.decideBy) : t(COPY.protection.lastDay)}
                                    {' '}{t(COPY.protection.defaultRefund)}
                                </p>
                            </>
                        )}
                        {open && host && <p className="protection-deadline">{t(COPY.protection.hostWaiting, item.decideBy)}</p>}
                        {!open && (
                            <p className="protection-result">
                                {t(COPY.protection.status[item.status] || COPY.protection.status.CLOSED,
                                    item.refundAmount != null && Number(item.refundAmount) > 0 ? formatMoney(item.refundAmount) : null,
                                    item.newCheckIn, item.newCheckOut)}
                            </p>
                        )}
                    </article>
                );
            })}
        </section>
    );
};

export default ProtectionCases;
