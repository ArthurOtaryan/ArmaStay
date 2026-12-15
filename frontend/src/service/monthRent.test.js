import { occupyingIsoNights } from './guestCalendar';
import {
    isMonthBlocked,
    listRentMonths,
    rangeHasBlocked,
    stayFromMonths
} from './monthRent';

const TODAY = new Date(2026, 9, 30);

const novemberStays = [
    { status: 'CONFIRMED', checkInDate: '2026-11-02', checkOutDate: '2026-11-06' },
    { status: 'CONFIRMED', checkInDate: '2026-11-18', checkOutDate: '2026-11-21' }
];

describe('month rent', () => {
    test('a month with two separate stays cannot be rented, later free months can', () => {
        const occupied = occupyingIsoNights(novemberStays, [], TODAY.getTime());
        expect(isMonthBlocked(2026, 11, occupied, TODAY)).toBe(true);
        expect(isMonthBlocked(2026, 12, occupied, TODAY)).toBe(false);
        expect(isMonthBlocked(2027, 6, occupied, TODAY)).toBe(false);
        expect(isMonthBlocked(2026, 10, occupied, TODAY)).toBe(true);
    });

    test('December through June is one stay from 1 Dec to 1 Jul', () => {
        const stay = stayFromMonths({ year: 2026, month: 12 }, { year: 2027, month: 6 });
        expect(stay.checkIn).toEqual(new Date(2026, 11, 1));
        expect(stay.checkOut).toEqual(new Date(2027, 6, 1));
        expect(rangeHasBlocked(
            { year: 2026, month: 12 },
            { year: 2027, month: 6 },
            ['2026-11']
        )).toBe(false);
    });

    test('a booked month in the middle blocks the stretch', () => {
        expect(rangeHasBlocked(
            { year: 2026, month: 12 },
            { year: 2027, month: 6 },
            ['2027-03']
        )).toBe(true);
    });

    test('checkout morning does not block the next month', () => {
        const occupied = occupyingIsoNights([
            { status: 'CONFIRMED', checkInDate: '2026-10-28', checkOutDate: '2026-11-01' }
        ], [], TODAY.getTime());
        expect(occupied).toContain('2026-10-31');
        expect(occupied).not.toContain('2026-11-01');
        expect(isMonthBlocked(2026, 11, occupied, TODAY)).toBe(false);
    });

    test('the grid starts at the current month', () => {
        const months = listRentMonths(TODAY, 9);
        expect(months[0]).toEqual({ year: 2026, month: 10 });
        expect(months[8]).toEqual({ year: 2027, month: 6 });
    });
});
