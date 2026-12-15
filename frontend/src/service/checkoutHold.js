import ApiService from './ApiService';

const STORAGE_KEY = 'hbPendingCheckout';
const RELEASE_DELAY_MS = 400;

let paymentPagesOpen = 0;
const inflightCheckouts = new Map();

export function checkoutStayKey(stay) {
    if (!stay) {
        return '';
    }
    return [
        stay.roomId,
        stay.checkInDate,
        stay.checkOutDate,
        stay.numOfAdults,
        stay.numOfChildren,
        stay.linkedEventId || ''
    ].join('|');
}

export function createCheckoutOnce(stay, createFn) {
    const key = checkoutStayKey(stay);
    if (!key || typeof createFn !== 'function') {
        return createFn(stay);
    }
    if (inflightCheckouts.has(key)) {
        return inflightCheckouts.get(key);
    }
    const request = Promise.resolve().then(() => createFn(stay)).finally(() => {
        inflightCheckouts.delete(key);
    });
    inflightCheckouts.set(key, request);
    return request;
}

export function rememberPendingCheckout(bookingId) {
    if (bookingId == null) {
        return;
    }
    sessionStorage.setItem(STORAGE_KEY, String(bookingId));
}

export function clearPendingCheckout() {
    sessionStorage.removeItem(STORAGE_KEY);
}

export function pendingCheckoutId() {
    const raw = sessionStorage.getItem(STORAGE_KEY);
    if (!raw) {
        return null;
    }
    const id = Number(raw);
    return Number.isFinite(id) ? id : null;
}

export function trackPaymentPage() {
    paymentPagesOpen += 1;
    return () => {
        paymentPagesOpen = Math.max(0, paymentPagesOpen - 1);
    };
}

export function paymentPageIsOpen() {
    return paymentPagesOpen > 0;
}

export async function releasePendingCheckout({ keepalive = false } = {}) {
    const bookingId = pendingCheckoutId();
    if (!bookingId) {
        return;
    }
    clearPendingCheckout();
    if (!ApiService.isAuthenticated()) {
        return;
    }
    try {
        if (keepalive && typeof fetch === 'function') {
            await fetch(`${ApiService.BASE_URL}/bookings/abandon/${bookingId}`, {
                method: 'POST',
                headers: ApiService.getHeader(),
                credentials: 'include',
                keepalive: true
            });
            return;
        }
        await ApiService.abandonCheckout(bookingId);
    } catch (error) {
        // Dates also expire after the 15-minute pending hold if this request fails.
    }
}

export function scheduleReleaseIfPaymentPageClosed() {
    const bookingId = pendingCheckoutId();
    if (!bookingId) {
        return;
    }
    window.setTimeout(() => {
        if (!paymentPageIsOpen() && pendingCheckoutId() === bookingId) {
            releasePendingCheckout();
        }
    }, RELEASE_DELAY_MS);
}

export function resetCheckoutHoldForTests() {
    paymentPagesOpen = 0;
    inflightCheckouts.clear();
    clearPendingCheckout();
}
