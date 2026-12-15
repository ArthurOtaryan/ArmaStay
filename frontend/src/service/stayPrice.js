export const GROUP_DISCOUNT_AFTER_GUESTS = 4;
export const GROUP_DISCOUNT_RATE = 0.05;
export const MONTH_NIGHTS = 30;
const MS_PER_DAY = 1000 * 60 * 60 * 24;

export function monthlyFromNightly(nightlyPrice) {
    const amount = Number(nightlyPrice);
    if (!Number.isFinite(amount)) {
        return 0;
    }
    return amount * MONTH_NIGHTS;
}

export function scaleDisplayedPrice(raw, factor) {
    if (raw === '' || raw == null) {
        return '';
    }
    const amount = Number(raw);
    if (!Number.isFinite(amount)) {
        return String(raw);
    }
    const rounded = Math.round(amount * factor * 100) / 100;
    return String(rounded);
}

export function stayNights(startDate, endDate) {
    if (!startDate || !endDate) {
        return 0;
    }
    const days = Math.round((endDate.getTime() - startDate.getTime()) / MS_PER_DAY);
    return Math.max(1, days);
}

/**
 * nightlyPrices (optional): the server's price for each night, including event prices the host accepted.
 * When it matches the number of nights it is summed; otherwise the base price is used for every night.
 */
export function quoteStay({ nightlyPrice, startDate, endDate, totalGuests, nightlyPrices }) {
    const nights = stayNights(startDate, endDate);
    const perNight = Array.isArray(nightlyPrices) && nightlyPrices.length === nights;
    const subtotal = perNight
        ? Math.round(nightlyPrices.reduce((sum, price) => sum + Number(price), 0) * 100) / 100
        : Number(nightlyPrice) * nights;
    const discount = totalGuests >= GROUP_DISCOUNT_AFTER_GUESTS
        ? subtotal * GROUP_DISCOUNT_RATE
        : 0;
    return {
        nights,
        subtotal,
        discount,
        total: subtotal - discount
    };
}
