import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import RoomDetailsPage from './RoomDetailsPage';
import ApiService from '../../service/ApiService';
import { UiLocaleProvider } from '../../context/UiLocaleContext';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: {
        isAuthenticated: jest.fn(() => false),
        isLandlord: jest.fn(() => false),
        getRoomById: jest.fn(),
        getRoomDemand: jest.fn(() => Promise.resolve({ data: null })),
        getNightlyPrices: jest.fn(() => Promise.resolve({ data: null })),
        getReviewSummary: jest.fn(() => Promise.resolve({ data: null })),
        getHonesty: jest.fn(() => Promise.resolve(null)),
        getUserProfile: jest.fn(),
        getRoomReviews: jest.fn(() => Promise.resolve({ reviewList: [] })),
        openHostThread: jest.fn()
    }
}));

jest.mock('../Map', () => () => null);
jest.mock('leaflet/dist/leaflet.css', () => ({}));

jest.mock('../../context/FxRatesContext', () => ({
    useMoney: () => ({
        formatMoney: (value) => String(value),
        formatMoneyPerNight: (value) => String(value)
    })
}));

const room = {
    id: 3,
    hotelName: 'Cascade Plaza',
    roomType: 'Deluxe',
    propertyKind: 'HOTEL',
    city: 'Yerevan',
    roomPrice: 120,
    maxAdults: 2,
    maxChildren: 1,
    apartmentRooms: 1,
    bookings: [],
    stayBlocks: [],
    images: []
};

const renderPage = () => render(
    <UiLocaleProvider>
        <MemoryRouter initialEntries={['/room-details-book/3']}>
            <Routes>
                <Route path="/room-details-book/:roomId" element={<RoomDetailsPage />} />
                <Route path="/login" element={<p>login page</p>} />
            </Routes>
        </MemoryRouter>
    </UiLocaleProvider>
);

describe('RoomDetailsPage for visitors who are not signed in', () => {
    afterEach(() => jest.clearAllMocks());

    it('shows the listing without asking to sign in first', async () => {
        ApiService.getRoomById.mockResolvedValue({ room });

        renderPage();

        expect(await screen.findAllByText(/Cascade Plaza/)).not.toHaveLength(0);
        expect(ApiService.getUserProfile).not.toHaveBeenCalled();
        expect(await screen.findByText(/sign in to leave a review/i)).toBeInTheDocument();
    });

    it('sends the visitor to sign in only when they try to book', async () => {
        ApiService.getRoomById.mockResolvedValue({ room });
        renderPage();
        await screen.findAllByText(/Cascade Plaza/);

        const bookButton = document.querySelector('.book-now-button, .confirm-booking, button.book-button')
            || screen.getAllByRole('button').find((button) => /book|брон|ամրագր/i.test(button.textContent));
        fireEvent.click(bookButton);

        await waitFor(() => expect(screen.getByText('login page')).toBeInTheDocument());
    });
});
