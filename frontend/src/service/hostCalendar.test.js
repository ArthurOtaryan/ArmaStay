import { monthGrid, occupiedSet, occupancyCaption, shiftMonth, toIsoDate, WEEKDAYS, weekContaining, orderedRange, exclusiveEnd, eachIsoNight, rangeTouches, nextClosedRange } from './hostCalendar';

describe('host calendar month', () => {
    test('builds a Monday-first September 2026 grid', () => {
        const cells = monthGrid(2026, 9);
        expect(WEEKDAYS[0]).toBe('Mon');
        expect(cells.slice(0, 1)).toEqual([null]);
        expect(cells[1]).toBe(1);
        expect(cells[cells.length - 1]).toBe(30);
    });

    test('marks occupied ISO nights', () => {
        const busy = occupiedSet(['2026-09-10', '2026-09-11']);
        expect(busy.has(toIsoDate(2026, 9, 10))).toBe(true);
        expect(busy.has(toIsoDate(2026, 9, 12))).toBe(false);
    });

    test('shifts month across year boundary', () => {
        expect(shiftMonth(2026, 12, 1)).toEqual({ year: 2027, month: 1 });
        expect(shiftMonth(2026, 1, -1)).toEqual({ year: 2025, month: 12 });
    });

    test('formats occupancy percent from occupied nights', () => {
        expect(occupancyCaption(6.7, 2, 30)).toBe('6.7% · 2/30 occupied nights');
        expect(occupancyCaption(0, 0, 31)).toBe('0.0% · 0/31 occupied nights');
    });

    test('week containing a Thursday is Monday to Sunday', () => {
        expect(weekContaining('2026-09-24')).toEqual({ start: '2026-09-21', end: '2026-09-27' });
    });

    test('ordered range and exclusive checkout morning', () => {
        expect(orderedRange('2026-10-17', '2026-10-10')).toEqual({ start: '2026-10-10', end: '2026-10-17' });
        expect(exclusiveEnd('2026-10-17')).toBe('2026-10-18');
        expect(eachIsoNight('2026-10-10', '2026-10-12')).toEqual([
            '2026-10-10',
            '2026-10-11',
            '2026-10-12'
        ]);
        expect(rangeTouches('2026-10-10', '2026-10-12', occupiedSet(['2026-10-11']))).toBe(true);
        expect(rangeTouches('2026-10-10', '2026-10-12', occupiedSet(['2026-10-13']))).toBe(false);
    });

    test('second click completes the range instead of restarting it', () => {
        expect(nextClosedRange('', '', '2026-10-01')).toEqual({ start: '2026-10-01', end: '' });
        expect(nextClosedRange('2026-10-01', '', '2026-10-08')).toEqual({
            start: '2026-10-01',
            end: '2026-10-08'
        });
        expect(nextClosedRange('2026-10-01', '2026-10-08', '2026-10-15')).toEqual({
            start: '2026-10-15',
            end: ''
        });
    });
});
