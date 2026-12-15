import { bookingOccupiesDates } from './bookingStatus';
import { addDaysIso, eachIsoNight, toIsoDate } from './hostCalendar';

function nightsInStay(startDate, endDate) {
    if (!startDate || !endDate) {
        return [];
    }
    const lastInclusive = addDaysIso(endDate, -1);
    if (String(lastInclusive) < String(startDate)) {
        return [];
    }
    return eachIsoNight(startDate, lastInclusive);
}

export function occupyingIsoNights(bookings = [], stayBlocks = [], now = Date.now()) {
    const nights = new Set();
    (bookings || []).forEach((booking) => {
        if (!bookingOccupiesDates(booking, now)) {
            return;
        }
        nightsInStay(booking.checkInDate, booking.checkOutDate).forEach((iso) => nights.add(iso));
    });
    (stayBlocks || []).forEach((block) => {
        nightsInStay(block.startDate, block.endDate).forEach((iso) => nights.add(iso));
    });
    return [...nights].sort();
}

export function checkoutMorningIso(bookings = [], stayBlocks = [], now = Date.now()) {
    const mornings = new Set();
    (bookings || []).forEach((booking) => {
        if (!bookingOccupiesDates(booking, now) || !booking.checkInDate) {
            return;
        }
        mornings.add(booking.checkInDate);
    });
    (stayBlocks || []).forEach((block) => {
        if (block?.startDate) {
            mornings.add(block.startDate);
        }
    });
    return mornings;
}

export function isoToLocalDate(iso) {
    const [year, month, day] = String(iso || '').split('-').map(Number);
    if (!year || !month || !day) {
        return null;
    }
    return new Date(year, month - 1, day);
}

export function localDateToIso(date) {
    if (!date) {
        return '';
    }
    const value = date instanceof Date ? date : new Date(date);
    if (Number.isNaN(value.getTime())) {
        return '';
    }
    return toIsoDate(value.getFullYear(), value.getMonth() + 1, value.getDate());
}

export function excludeDatesForCheckIn(bookings, stayBlocks, now) {
    return occupyingIsoNights(bookings, stayBlocks, now).map(isoToLocalDate).filter(Boolean);
}

export function excludeDatesForCheckOut(bookings, stayBlocks, now) {
    const mornings = checkoutMorningIso(bookings, stayBlocks, now);
    return occupyingIsoNights(bookings, stayBlocks, now)
        .filter((iso) => !mornings.has(iso))
        .map(isoToLocalDate)
        .filter(Boolean);
}

export function selectedRangeHitsOccupied(checkIn, checkOut, occupiedIso) {
    const start = localDateToIso(checkIn);
    const endExclusive = localDateToIso(checkOut);
    if (!start || !endExclusive) {
        return false;
    }
    const lastInclusive = addDaysIso(endExclusive, -1);
    const occupied = occupiedIso instanceof Set ? occupiedIso : new Set(occupiedIso);
    return eachIsoNight(start, lastInclusive).some((iso) => occupied.has(iso));
}
