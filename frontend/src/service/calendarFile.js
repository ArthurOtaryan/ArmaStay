/** An .ics calendar event for a booked stay: all-day, from check-in to check-out (the end date is exclusive). */
const compact = (iso) => String(iso || '').slice(0, 10).replace(/-/g, '');
const escape = (text) => String(text || '')
    .replace(/\\/g, '\\\\')
    .replace(/;/g, '\\;')
    .replace(/,/g, '\\,')
    .replace(/\r?\n/g, '\\n');

export function stayCalendarText({ code, title, place, checkIn, checkOut, url }) {
    return [
        'BEGIN:VCALENDAR',
        'VERSION:2.0',
        'PRODID:-//ArmaStay//Booking//EN',
        'BEGIN:VEVENT',
        `UID:${escape(code || `${compact(checkIn)}-${compact(checkOut)}`)}@armastay`,
        `DTSTART;VALUE=DATE:${compact(checkIn)}`,
        `DTEND;VALUE=DATE:${compact(checkOut)}`,
        `SUMMARY:${escape(`ArmaStay: ${title || ''}`.trim())}`,
        place ? `LOCATION:${escape(place)}` : null,
        `DESCRIPTION:${escape([code && `Booking ${code}`, url].filter(Boolean).join('\n'))}`,
        'END:VEVENT',
        'END:VCALENDAR'
    ].filter(Boolean).join('\r\n');
}

/** Saves the event as a file the guest's calendar opens. */
export function downloadStayCalendar(stay) {
    const blob = new Blob([stayCalendarText(stay)], { type: 'text/calendar;charset=utf-8' });
    const link = document.createElement('a');
    link.href = URL.createObjectURL(blob);
    link.download = `armastay-${stay.code || 'stay'}.ics`;
    document.body.appendChild(link);
    link.click();
    link.remove();
    setTimeout(() => URL.revokeObjectURL(link.href), 1000);
}
