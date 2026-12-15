import { shiftMonth, toIsoDate } from './hostCalendar';

export function monthKey(year, month) {
    return `${year}-${String(month).padStart(2, '0')}`;
}

export function monthIndex(year, month) {
    return year * 12 + (month - 1);
}

export function fromMonthIndex(index) {
    return {
        year: Math.floor(index / 12),
        month: (index % 12) + 1
    };
}

export function listRentMonths(today = new Date(), count = 18) {
    let year = today.getFullYear();
    let month = today.getMonth() + 1;
    const months = [];
    for (let i = 0; i < count; i += 1) {
        months.push({ year, month });
        const next = shiftMonth(year, month, 1);
        year = next.year;
        month = next.month;
    }
    return months;
}

export function isMonthBlocked(year, month, occupiedIso, today = new Date()) {
    const start = toIsoDate(year, month, 1);
    const next = shiftMonth(year, month, 1);
    const endExclusive = toIsoDate(next.year, next.month, 1);
    const todayIso = toIsoDate(today.getFullYear(), today.getMonth() + 1, today.getDate());
    if (todayIso > start) {
        return true;
    }
    const occupied = occupiedIso instanceof Set ? occupiedIso : new Set(occupiedIso || []);
    for (const iso of occupied) {
        if (iso >= start && iso < endExclusive) {
            return true;
        }
    }
    return false;
}

export function rangeHasBlocked(start, end, blockedKeys) {
    const blocked = blockedKeys instanceof Set ? blockedKeys : new Set(blockedKeys || []);
    let index = monthIndex(start.year, start.month);
    const last = monthIndex(end.year, end.month);
    const step = last >= index ? 1 : -1;
    while (index !== last) {
        index += step;
        const point = fromMonthIndex(index);
        if (blocked.has(monthKey(point.year, point.month))) {
            return true;
        }
    }
    return false;
}

export function stayFromMonths(start, end) {
    const finish = end || start;
    const startIndex = monthIndex(start.year, start.month);
    const endIndex = monthIndex(finish.year, finish.month);
    const lo = startIndex <= endIndex ? start : finish;
    const hi = startIndex <= endIndex ? finish : start;
    const after = shiftMonth(hi.year, hi.month, 1);
    return {
        checkIn: new Date(lo.year, lo.month - 1, 1),
        checkOut: new Date(after.year, after.month - 1, 1)
    };
}

export function monthShortLabel(year, month, locale = 'en') {
    const tag = locale === 'ru' ? 'ru-RU' : locale === 'hy' ? 'hy-AM' : 'en-US';
    return new Date(year, month - 1, 1).toLocaleDateString(tag, { month: 'short' });
}

export function monthAriaLabel(year, month, locale = 'en') {
    const tag = locale === 'ru' ? 'ru-RU' : locale === 'hy' ? 'hy-AM' : 'en-US';
    return new Date(year, month - 1, 1).toLocaleDateString(tag, { month: 'long', year: 'numeric' });
}
