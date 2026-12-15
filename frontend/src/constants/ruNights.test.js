import { COPY, ruNights } from './uiCopy';

test('Russian nights have the right ending', () => {
    expect([1, 2, 3, 4, 5, 11, 12, 14, 21, 22, 25].map((n) => `${n} ${ruNights(n)}`)).toEqual([
        '1 ночь', '2 ночи', '3 ночи', '4 ночи', '5 ночей', '11 ночей', '12 ночей', '14 ночей', '21 ночь', '22 ночи', '25 ночей'
    ]);
    expect(COPY.booking.nightsCount.ru(3)).toBe('3 ночи');
});
