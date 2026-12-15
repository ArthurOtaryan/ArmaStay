import { t } from '../constants/uiLocale';
import { COPY } from '../constants/uiCopy';

export const PENDING_HOLD_MS = 15 * 60 * 1000;

export function bookingOccupiesDates(booking, now = Date.now()) {
    if (!booking) {
        return false;
    }
    const status = booking.status || 'CONFIRMED';
    if (status === 'CANCELLED') {
        return false;
    }
    if (status === 'PENDING_PAYMENT') {
        const created = booking.createdAt ? new Date(booking.createdAt).getTime() : NaN;
        if (!Number.isFinite(created)) {
            return false;
        }
        return now - created < PENDING_HOLD_MS;
    }
    return true;
}

export function bookingStatusLabel(status, locale = 'en') {
    const entry = COPY.status[status];
    if (entry) {
        return t(entry, locale);
    }
    return status || t(COPY.status.CONFIRMED, locale);
}
