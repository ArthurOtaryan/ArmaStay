import { formatMoney, formatMoneyPerMonth, formatMoneyPerNight, PRICE_CAPTION, PRICE_UNIT, priceCaption, convertFromUsd, convertToUsd } from './money';
import { FALLBACK_USD_RATES } from './fxRates';

describe('money display', () => {
    test('english stays Stripe USD test units and never mixes $ with AMD', () => {
        expect(PRICE_UNIT).toBe('USD');
        expect(PRICE_CAPTION).toBe('test units / Stripe USD');
        expect(formatMoney(194)).toBe('194.00 USD');
        expect(formatMoneyPerNight(80.5)).toBe('80.50 USD/night');
        expect(formatMoney(194)).not.toMatch(/\$/);
        expect(formatMoney(194)).not.toMatch(/AMD|֏/i);
        expect(PRICE_CAPTION).not.toMatch(/Idram|ЦБ/i);
        expect(priceCaption('en')).toBe(PRICE_CAPTION);
        expect(priceCaption('ru')).not.toMatch(/Idram|ЦБ/i);
        expect(priceCaption('hy')).not.toMatch(/Idram|ЦБ/i);
    });

    test('russian shows rubles and armenian shows dram from the USD catalog amount', () => {
        expect(formatMoney(100, 'ru')).toBe('9 500 ₽');
        expect(formatMoneyPerNight(100, 'ru')).toBe('9 500 ₽/ночь');
        expect(formatMoneyPerMonth(100, 'ru')).toBe('9 500 ₽/мес');
        expect(formatMoney(100, 'hy')).toBe('39 000 ֏');
        expect(formatMoneyPerNight(100, 'hy')).toBe('39 000 ֏/գիշեր');
        expect(formatMoneyPerMonth(600000)).toBe('600000.00 USD/month');
        expect(formatMoney(100, 'ru')).not.toMatch(/\$/);
        expect(formatMoney(100, 'hy')).not.toMatch(/\$/);
    });

    test('converts with live rates when they are passed in', () => {
        const live = { USD: 1, AMD: 400, RUB: 80 };
        expect(formatMoney(10, 'hy', live)).toBe('4 000 ֏');
        expect(formatMoney(10, 'ru', live)).toBe('800 ₽');
        expect(convertFromUsd(10, 'AMD', live)).toBe(4000);
        expect(convertToUsd(4000, 'AMD', live)).toBe(10);
        expect(convertToUsd(80, 'RUB', live)).toBe(1);
        expect(convertFromUsd(2, 'USD', FALLBACK_USD_RATES)).toBe(2);
    });
});
