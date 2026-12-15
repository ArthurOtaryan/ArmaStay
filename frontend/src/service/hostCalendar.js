export function pad2(value) {
    return String(value).padStart(2, '0');
}

export function toIsoDate(year, month, day) {
    return `${year}-${pad2(month)}-${pad2(day)}`;
}

export function shiftMonth(year, month, delta) {
    const date = new Date(year, month - 1 + delta, 1);
    return { year: date.getFullYear(), month: date.getMonth() + 1 };
}

export function monthLabel(year, month, locale = 'en-US') {
    return new Date(year, month - 1, 1).toLocaleDateString(locale, {
        month: 'long',
        year: 'numeric'
    });
}

/** Monday-first cells for a month. Empty slots are null. */
export function monthGrid(year, month) {
    const first = new Date(year, month - 1, 1);
    const mondayOffset = (first.getDay() + 6) % 7;
    const daysInMonth = new Date(year, month, 0).getDate();
    const cells = [];
    for (let i = 0; i < mondayOffset; i += 1) {
        cells.push(null);
    }
    for (let day = 1; day <= daysInMonth; day += 1) {
        cells.push(day);
    }
    return cells;
}

export function occupiedSet(occupiedDates = []) {
    return new Set(occupiedDates);
}

export function occupancyCaption(percent, occupiedNightCount, nightsInMonth) {
    const days = Number(nightsInMonth) || 0;
    const occupied = Number(occupiedNightCount) || 0;
    const value = Number(percent);
    const pct = Number.isFinite(value) ? value : 0;
    return `${pct.toFixed(1)}% · ${occupied}/${days} occupied nights`;
}

export function addDaysIso(iso, days) {
    const [year, month, day] = String(iso).split('-').map(Number);
    const date = new Date(Date.UTC(year, month - 1, day + Number(days || 0)));
    return toIsoDate(date.getUTCFullYear(), date.getUTCMonth() + 1, date.getUTCDate());
}

export function todayIso() {
    const now = new Date();
    return toIsoDate(now.getFullYear(), now.getMonth() + 1, now.getDate());
}

export function compareIso(left, right) {
    return String(left).localeCompare(String(right));
}

export function orderedRange(first, second) {
    if (!first) {
        return null;
    }
    if (!second) {
        return { start: first, end: first };
    }
    return compareIso(first, second) <= 0
        ? { start: first, end: second }
        : { start: second, end: first };
}

export function eachIsoNight(startInclusive, endInclusive) {
    const range = orderedRange(startInclusive, endInclusive);
    if (!range) {
        return [];
    }
    const nights = [];
    let cursor = range.start;
    while (compareIso(cursor, range.end) <= 0) {
        nights.push(cursor);
        cursor = addDaysIso(cursor, 1);
    }
    return nights;
}

export function exclusiveEnd(endInclusive) {
    return addDaysIso(endInclusive, 1);
}

export function weekContaining(iso) {
    const [year, month, day] = String(iso).split('-').map(Number);
    const date = new Date(Date.UTC(year, month - 1, day));
    const offset = (date.getUTCDay() + 6) % 7;
    const monday = addDaysIso(iso, -offset);
    return { start: monday, end: addDaysIso(monday, 6) };
}

export function nextClosedRange(rangeStart, rangeEnd, clickedIso) {
    if (!clickedIso) {
        return { start: '', end: '' };
    }
    if (!rangeStart || rangeEnd) {
        return { start: clickedIso, end: '' };
    }
    return { start: rangeStart, end: clickedIso };
}

export function rangeTouches(start, end, busy) {
    return eachIsoNight(start, end).some((iso) => busy.has(iso));
}

export const WEEKDAYS = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];

export const STAY_BLOCK_REASONS = [
    { value: 'RENOVATION', en: 'Renovation', ru: 'Капитальный ремонт', hy: 'Կապիտալ վերանորոգում' },
    { value: 'MAINTENANCE', en: 'Maintenance', ru: 'Текущий ремонт', hy: 'Ընթացիկ սպասարկում' },
    { value: 'PERSONAL', en: 'Personal use', ru: 'Личное использование', hy: 'Անձնական օգտագործում' },
    { value: 'OTHER', en: 'Other', ru: 'Другое', hy: 'Այլ' }
];
