import { refundSchedule } from './refundSchedule';

const day = (iso) => new Date(`${iso}T12:00:00`);
const plain = (steps) => steps.map((step) => [step.percent, step.lastDay.toISOString().slice(0, 10)]);
const iso = (date) => `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;
const local = (steps) => steps.map((step) => [step.percent, iso(step.lastDay)]);

test('flexible and hotel rooms: full refund until the day before check-in', () => {
    expect(local(refundSchedule('FLEXIBLE', day('2026-07-20'), day('2026-07-01')))).toEqual([[100, '2026-07-19']]);
    expect(local(refundSchedule(null, day('2026-07-20'), day('2026-07-01')))).toEqual([[100, '2026-07-19']]);
});

test('moderate and strict follow the backend days', () => {
    expect(local(refundSchedule('MODERATE', day('2026-07-20'), day('2026-07-01')))).toEqual([[100, '2026-07-15'], [50, '2026-07-19']]);
    expect(local(refundSchedule('STRICT', day('2026-07-20'), day('2026-07-01')))).toEqual([[100, '2026-07-06'], [50, '2026-07-13']]);
});

test('drops steps already passed', () => {
    expect(local(refundSchedule('STRICT', day('2026-07-20'), day('2026-07-10')))).toEqual([[50, '2026-07-13']]);
    expect(refundSchedule('STRICT', day('2026-07-20'), day('2026-07-15'))).toEqual([]);
    expect(refundSchedule('FLEXIBLE', day('2026-07-20'), day('2026-07-20'))).toEqual([]);
    expect(plain(refundSchedule('FLEXIBLE', null))).toEqual([]);
});
