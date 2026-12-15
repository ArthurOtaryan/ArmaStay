import {
    occupyingIsoNights,
    excludeDatesForCheckIn,
    excludeDatesForCheckOut,
    selectedRangeHitsOccupied,
    localDateToIso
} from './guestCalendar';

const NOW = Date.parse('2026-09-21T18:00:00Z');

const confirmed = {
    status: 'CONFIRMED',
    checkInDate: '2026-10-10',
    checkOutDate: '2026-10-15'
};

const livePending = {
    status: 'PENDING_PAYMENT',
    createdAt: '2026-09-21T17:50:00Z',
    checkInDate: '2026-11-01',
    checkOutDate: '2026-11-03'
};

const stalePending = {
    status: 'PENDING_PAYMENT',
    createdAt: '2026-09-21T17:00:00Z',
    checkInDate: '2026-11-10',
    checkOutDate: '2026-11-12'
};

const cancelled = {
    status: 'CANCELLED',
    checkInDate: '2026-12-01',
    checkOutDate: '2026-12-05'
};

const renovation = {
    startDate: '2026-10-01',
    endDate: '2026-10-09'
};

describe('guest calendar excludeDates', () => {
    test('CONFIRMED nights are occupied, checkout morning is free', () => {
        expect(occupyingIsoNights([confirmed], [], NOW)).toEqual([
            '2026-10-10',
            '2026-10-11',
            '2026-10-12',
            '2026-10-13',
            '2026-10-14'
        ]);
    });

    test('live PENDING holds dates, expired PENDING and CANCELLED do not', () => {
        const nights = occupyingIsoNights([livePending, stalePending, cancelled], [], NOW);
        expect(nights).toEqual(['2026-11-01', '2026-11-02']);
    });

    test('host stay-blocks occupy the same nights guests cannot pick', () => {
        expect(occupyingIsoNights([], [renovation], NOW)).toEqual([
            '2026-10-01',
            '2026-10-02',
            '2026-10-03',
            '2026-10-04',
            '2026-10-05',
            '2026-10-06',
            '2026-10-07',
            '2026-10-08'
        ]);
    });

    test('check-in excludeDates covers booked nights as local dates', () => {
        const excluded = excludeDatesForCheckIn([confirmed], [renovation], NOW);
        expect(excluded.map(localDateToIso)).toEqual([
            '2026-10-01',
            '2026-10-02',
            '2026-10-03',
            '2026-10-04',
            '2026-10-05',
            '2026-10-06',
            '2026-10-07',
            '2026-10-08',
            '2026-10-10',
            '2026-10-11',
            '2026-10-12',
            '2026-10-13',
            '2026-10-14'
        ]);
    });

    test('check-out can land on the morning a stay begins', () => {
        const excluded = excludeDatesForCheckOut([confirmed], [renovation], NOW).map(localDateToIso);
        expect(excluded).not.toContain('2026-10-01');
        expect(excluded).not.toContain('2026-10-10');
        expect(excluded).toContain('2026-10-08');
        expect(excluded).toContain('2026-10-14');
    });

    test('selected range overlapping occupied nights is rejected', () => {
        expect(selectedRangeHitsOccupied(
            new Date(2026, 9, 12),
            new Date(2026, 9, 16),
            occupyingIsoNights([confirmed], [], NOW)
        )).toBe(true);
        expect(selectedRangeHitsOccupied(
            new Date(2026, 9, 16),
            new Date(2026, 9, 18),
            occupyingIsoNights([confirmed], [], NOW)
        )).toBe(false);
    });
});
