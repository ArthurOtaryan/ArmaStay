import { FALLBACK_USD_RATES } from './fxRates';

/** Stored catalog and Stripe charge unit. Display may convert. */
export const PRICE_UNIT = 'USD';
export const PRICE_CAPTION = 'test units / Stripe USD';

export const DISPLAY_CURRENCY = {
    en: 'USD',
    ru: 'RUB',
    hy: 'AMD'
};

const PER_NIGHT = { en: '/night', ru: '/ночь', hy: '/գիշեր' };
const PER_MONTH = { en: '/month', ru: '/мес', hy: '/ամիս' };

export function currencyForLocale(locale = 'en') {
    return DISPLAY_CURRENCY[locale] || DISPLAY_CURRENCY.en;
}

export function convertFromUsd(usd, currency, rates = FALLBACK_USD_RATES) {
    const amount = Number(usd);
    const safe = Number.isFinite(amount) ? amount : 0;
    if (!currency || currency === 'USD') {
        return safe;
    }
    const rate = Number(rates?.[currency]);
    if (!Number.isFinite(rate) || rate <= 0) {
        return safe;
    }
    return safe * rate;
}

export function convertToUsd(displayAmount, currency, rates = FALLBACK_USD_RATES) {
    const amount = Number(displayAmount);
    if (!Number.isFinite(amount)) {
        return NaN;
    }
    if (!currency || currency === 'USD') {
        return amount;
    }
    const rate = Number(rates?.[currency]);
    if (!Number.isFinite(rate) || rate <= 0) {
        return amount;
    }
    return amount / rate;
}

export function groupThousands(value) {
    const rounded = Math.round(Number(value) || 0);
    const sign = rounded < 0 ? '-' : '';
    const digits = String(Math.abs(rounded));
    return `${sign}${digits.replace(/\B(?=(\d{3})+(?!\d))/g, ' ')}`;
}

export function formatMoney(value, locale = 'en', rates = FALLBACK_USD_RATES) {
    const currency = currencyForLocale(locale);
    const converted = convertFromUsd(value, currency, rates);
    if (currency === 'USD') {
        const amount = Number.isFinite(converted) ? converted : 0;
        return `${amount.toFixed(2)} ${PRICE_UNIT}`;
    }
    if (currency === 'RUB') {
        return `${groupThousands(converted)} ₽`;
    }
    return `${groupThousands(converted)} ֏`;
}

export function formatMoneyPerNight(value, locale = 'en', rates = FALLBACK_USD_RATES) {
    return `${formatMoney(value, locale, rates)}${PER_NIGHT[locale] || PER_NIGHT.en}`;
}

export function formatMoneyPerMonth(value, locale = 'en', rates = FALLBACK_USD_RATES) {
    return `${formatMoney(value, locale, rates)}${PER_MONTH[locale] || PER_MONTH.en}`;
}

export function priceCaption(locale = 'en', source = 'fallback') {
    if (locale === 'ru') {
        return source === 'live'
            ? '₽ по сегодняшнему онлайн-курсу; оплата Stripe — USD'
            : '₽ по запасному курсу; оплата Stripe — USD';
    }
    if (locale === 'hy') {
        return source === 'live'
            ? '֏ այսօրվա առցանց կուրսով; վճարումը Stripe-ում՝ USD'
            : '֏ պահեստային կուրսով; վճարումը Stripe-ում՝ USD';
    }
    return PRICE_CAPTION;
}
