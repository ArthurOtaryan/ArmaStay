export const UI_LOCALES = ['en', 'ru', 'hy'];
export const DEFAULT_UI_LOCALE = 'en';
export const UI_LOCALE_KEY = 'hb-ui-locale';
export const DATE_LOCALES = { en: 'en-GB', ru: 'ru-RU', hy: 'hy-AM' };

export function formatUiDate(value, locale = DEFAULT_UI_LOCALE) {
    if (value == null || value === '') {
        return '';
    }
    const date = value instanceof Date ? value : new Date(value);
    if (Number.isNaN(date.getTime())) {
        return String(value);
    }
    return date.toLocaleDateString(DATE_LOCALES[locale] || DATE_LOCALES.en, {
        year: 'numeric',
        month: 'long',
        day: 'numeric'
    });
}

export function t(entry, locale = DEFAULT_UI_LOCALE, ...args) {
    if (entry == null) {
        return '';
    }
    if (typeof entry === 'string') {
        return entry;
    }
    const value = entry[locale] ?? entry.en ?? entry.ru ?? entry.hy;
    if (typeof value === 'function') {
        return value(...args);
    }
    return value ?? '';
}
