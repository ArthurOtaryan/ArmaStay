import { stayCalendarText } from './calendarFile';

test('an all-day event from check-in to check-out, with special characters escaped', () => {
    const text = stayCalendarText({
        code: 'AB12CD', title: 'Flat; quiet, centre', place: 'Yerevan, Abovyan 1',
        checkIn: '2027-03-10', checkOut: '2027-03-13', url: 'http://localhost/room-details-book/5'
    });
    expect(text).toContain('DTSTART;VALUE=DATE:20270310');
    expect(text).toContain('DTEND;VALUE=DATE:20270313');
    expect(text).toContain('SUMMARY:ArmaStay: Flat\\; quiet\\, centre');
    expect(text).toContain('LOCATION:Yerevan\\, Abovyan 1');
    expect(text).toContain('DESCRIPTION:Booking AB12CD\\nhttp://localhost/room-details-book/5');
    expect(text.startsWith('BEGIN:VCALENDAR\r\n')).toBe(true);
});
