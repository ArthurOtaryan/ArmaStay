import { monthlyFromNightly, quoteStay, scaleDisplayedPrice, stayNights } from './stayPrice';

describe('stayPrice', () => {
    test('10 to 15 October is 5 nights not 6', () => {
        const start = new Date(2026, 9, 10);
        const end = new Date(2026, 9, 15);

        expect(stayNights(start, end)).toBe(5);

        const quote = quoteStay({
            nightlyPrice: 150,
            startDate: start,
            endDate: end,
            totalGuests: 2
        });

        expect(quote.nights).toBe(5);
        expect(quote.total).toBe(750);
        expect(quote.discount).toBe(0);
    });

    test('group discount uses the same 5% rule from 4 guests', () => {
        const quote = quoteStay({
            nightlyPrice: 150,
            startDate: new Date(2026, 9, 10),
            endDate: new Date(2026, 9, 15),
            totalGuests: 4
        });

        expect(quote.discount).toBe(37.5);
        expect(quote.total).toBe(712.5);
    });

    test('a month of house rent is 30 nights', () => {
        expect(monthlyFromNightly(20000)).toBe(600000);
        expect(scaleDisplayedPrice('100', 30)).toBe('3000');
        expect(scaleDisplayedPrice('3000', 1 / 30)).toBe('100');
        expect(scaleDisplayedPrice('', 30)).toBe('');
    });
});
