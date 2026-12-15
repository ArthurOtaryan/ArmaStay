import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import BookingConfirmation from './BookingConfirmation';
import { UiLocaleProvider } from '../../context/UiLocaleContext';

const booking = {
    bookingConfirmationCode: 'AB12CD', checkInDate: '2027-03-10', checkOutDate: '2027-03-13', totalPrice: 120,
    room: { id: 5, city: 'Yerevan', roomPhotoUrl: 'a.jpg', propertyKind: 'HOUSE', hotelName: 'Opera Flat' }
};

test('keeps the booking number on screen with ways to go on, and does not jump away', () => {
    jest.useFakeTimers();
    render(<UiLocaleProvider><MemoryRouter><BookingConfirmation bookingData={booking} /></MemoryRouter></UiLocaleProvider>);
    jest.advanceTimersByTime(10000);
    expect(screen.getByText('AB12CD')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Copy/ })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Add to calendar/ })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'My trips' })).toHaveAttribute('href', '/profile');
    expect(screen.getByRole('link', { name: 'Home page' })).toHaveAttribute('href', '/home');
    jest.useRealTimers();
});
