import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import FindBookingPage from './FindBookingPage';
import ApiService from '../../service/ApiService';
import { UiLocaleProvider } from '../../context/UiLocaleContext';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: {
        isAuthenticated: jest.fn(),
        isAdmin: jest.fn(() => false),
        getUserProfile: jest.fn(),
        getBookingByConfirmationCode: jest.fn()
    }
}));

jest.mock('../../context/FxRatesContext', () => ({
    useMoney: () => ({
        formatMoneyPerNight: (value) => String(value)
    })
}));

const booking = {
    id: 7,
    bookingConfirmationCode: 'CONF-1',
    status: 'CONFIRMED',
    checkInDate: '2026-11-01',
    checkOutDate: '2026-11-03',
    numOfAdults: 2,
    numOfChildren: 0,
    user: { id: 1 },
    room: { hotelName: 'Sevan House', roomPrice: 100, apartmentRooms: 1 }
};

const renderPage = () => render(
    <UiLocaleProvider>
        <MemoryRouter>
            <FindBookingPage />
        </MemoryRouter>
    </UiLocaleProvider>
);

describe('FindBookingPage cancel guard', () => {
    afterEach(() => {
        jest.clearAllMocks();
    });

    test('hides cancel for a visitor who does not own the booking', async () => {
        ApiService.isAuthenticated.mockReturnValue(true);
        ApiService.getUserProfile.mockResolvedValue({ user: { id: 99 } });
        ApiService.getBookingByConfirmationCode.mockResolvedValue({ booking });

        renderPage();
        fireEvent.change(screen.getByLabelText(/confirmation code/i), { target: { value: 'CONF-1' } });
        fireEvent.click(screen.getByRole('button', { name: /find/i }));

        await waitFor(() => {
            expect(screen.getByText('CONF-1')).toBeInTheDocument();
        });
        expect(screen.queryByRole('button', { name: /cancel booking/i })).not.toBeInTheDocument();
    });
});
