import { fireEvent, render, screen } from '@testing-library/react';
import MonthRentCalendar from './MonthRentCalendar';
import { occupyingIsoNights } from '../../service/guestCalendar';

const TODAY = new Date(2026, 9, 30);

const novemberStays = [
    { status: 'CONFIRMED', checkInDate: '2026-11-02', checkOutDate: '2026-11-06' },
    { status: 'CONFIRMED', checkInDate: '2026-11-18', checkOutDate: '2026-11-21' }
];

describe('MonthRentCalendar', () => {
    test('blocks a partly booked month and accepts December through June', () => {
        const onChange = jest.fn();
        const occupied = occupyingIsoNights(novemberStays, [], TODAY.getTime());
        render(
            <MonthRentCalendar occupiedIso={occupied} today={TODAY} onChange={onChange} />
        );

        expect(screen.getByRole('button', { name: /November 2026/i })).toBeDisabled();
        expect(screen.getByRole('button', { name: /October 2026/i })).toBeDisabled();

        fireEvent.click(screen.getByRole('button', { name: /December 2026/i }));
        expect(onChange).toHaveBeenLastCalledWith({
            checkIn: new Date(2026, 11, 1),
            checkOut: new Date(2027, 0, 1)
        });

        fireEvent.click(screen.getByRole('button', { name: /June 2027/i }));
        expect(onChange).toHaveBeenLastCalledWith({
            checkIn: new Date(2026, 11, 1),
            checkOut: new Date(2027, 6, 1)
        });
        expect(screen.getByRole('button', { name: /March 2027/i })).toHaveAttribute('aria-pressed', 'true');
    });

    test('refuses a stretch that crosses a booked month', () => {
        const onChange = jest.fn();
        const occupied = occupyingIsoNights([
            { status: 'CONFIRMED', checkInDate: '2027-03-04', checkOutDate: '2027-03-08' }
        ], [], TODAY.getTime());
        render(
            <MonthRentCalendar occupiedIso={occupied} today={TODAY} onChange={onChange} />
        );

        fireEvent.click(screen.getByRole('button', { name: /December 2026/i }));
        fireEvent.click(screen.getByRole('button', { name: /June 2027/i }));
        expect(screen.getByRole('status')).toHaveTextContent(/booked month/i);
        expect(onChange).toHaveBeenLastCalledWith({
            checkIn: new Date(2026, 11, 1),
            checkOut: new Date(2027, 0, 1)
        });
    });
});
