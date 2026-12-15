import { bookingOccupiesDates, bookingStatusLabel } from './bookingStatus';

describe('bookingStatus', () => {
    test('cancelled bookings do not hold dates', () => {
        expect(bookingOccupiesDates({ status: 'CANCELLED' })).toBe(false);
    });

    test('confirmed bookings hold dates', () => {
        expect(bookingOccupiesDates({ status: 'CONFIRMED' })).toBe(true);
    });

    test('fresh pending payment holds dates', () => {
        const now = Date.parse('2026-09-18T06:00:00Z');
        expect(bookingOccupiesDates({
            status: 'PENDING_PAYMENT',
            createdAt: '2026-09-18T05:50:00Z'
        }, now)).toBe(true);
    });

    test('pending payment older than 15 minutes does not hold dates', () => {
        const now = Date.parse('2026-09-18T06:00:00Z');
        expect(bookingOccupiesDates({
            status: 'PENDING_PAYMENT',
            createdAt: '2026-09-18T05:44:00Z'
        }, now)).toBe(false);
    });

    test('pending payment without a createdAt does not hold dates forever', () => {
        expect(bookingOccupiesDates({ status: 'PENDING_PAYMENT' })).toBe(false);
    });

    test('status labels', () => {
        expect(bookingStatusLabel('PENDING_PAYMENT')).toBe('Awaiting payment');
        expect(bookingStatusLabel('CANCELLED')).toBe('Cancelled');
        expect(bookingStatusLabel('CONFIRMED')).toBe('Confirmed');
    });
});
