import { render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import RoomResult from './RoomResult';
import ApiService from '../../service/ApiService';
import { UiLocaleProvider } from '../../context/UiLocaleContext';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: {
        isAdmin: jest.fn(() => false),
        isLandlord: jest.fn(() => false),
        getPriceFairnessBatch: jest.fn()
    }
}));

jest.mock('../../context/FxRatesContext', () => ({
    useMoney: () => ({ formatMoneyPerNight: (value) => `$${value} / night`, formatMoneyPerMonth: (value) => `$${value} / month` })
}));

const rooms = [1, 2, 3, 4].map((id) => ({
    id, roomType: 'Deluxe', hotelName: `Hotel ${id}`, roomPrice: 100, maxAdults: 2, maxChildren: 0, propertyKind: 'HOTEL'
}));

const renderCards = (stay) => render(
    <UiLocaleProvider>
        <MemoryRouter>
            <RoomResult roomSearchResults={rooms} stay={stay} />
        </MemoryRouter>
    </UiLocaleProvider>
);

test('the heart sits next to the photo and does not open the card', () => {
    const { container } = render(
        <UiLocaleProvider>
            <MemoryRouter>
                <RoomResult roomSearchResults={[{ ...rooms[0], isFavorite: true }, { ...rooms[1], isFavorite: false }, rooms[2]]} />
            </MemoryRouter>
        </UiLocaleProvider>
    );
    expect(screen.getAllByRole('button', { name: 'Remove from favorites' })).toHaveLength(1);
    expect(screen.getAllByRole('button', { name: 'Save to favorites' })).toHaveLength(1);
    expect(container.querySelector('.room-image-container .favorite-button')).toBeNull();
});

describe('price traffic light on search cards', () => {
    beforeEach(() => jest.clearAllMocks());

    test('one batch request; icon + text marks; nothing for cards without data', async () => {
        ApiService.getPriceFairnessBatch.mockResolvedValue({
            data: [
                { roomId: 1, color: 'GREEN', enoughData: true, deviationPct: 2, reasonCodes: [] },
                { roomId: 2, color: 'YELLOW', enoughData: true, deviationPct: 25, reasonCodes: ['ABOVE_MARKET'] },
                { roomId: 3, color: 'RED', enoughData: true, deviationPct: 45, reasonCodes: ['EVENT_DEMAND'] },
                { roomId: 4, color: null, enoughData: false, deviationPct: null, reasonCodes: [] }
            ]
        });
        renderCards({ checkIn: '2026-12-10', checkOut: '2026-12-12', adults: 2 });

        expect(await screen.findByRole('img', { name: '25% above usual' })).toHaveTextContent('+25%');
        expect(screen.getByRole('img', { name: 'Well above usual: +45%' })).toHaveTextContent('+45%');
        expect(screen.getByRole('img', { name: 'Usual price' })).toBeInTheDocument();
        expect(screen.getAllByRole('img', { name: /usual/i })).toHaveLength(3);
        expect(ApiService.getPriceFairnessBatch).toHaveBeenCalledTimes(1);
        expect(ApiService.getPriceFairnessBatch).toHaveBeenCalledWith('2026-12-10', '2026-12-12', 2, [1, 2, 3, 4]);
    });

    test('the event protection badge is shown on protected listings only', async () => {
        render(
            <UiLocaleProvider>
                <MemoryRouter>
                    <RoomResult roomSearchResults={[{ ...rooms[0], eventProtection: true }, rooms[1]]} />
                </MemoryRouter>
            </UiLocaleProvider>
        );
        expect(screen.getAllByText(/Event protection/)).toHaveLength(1);
    });

    test('the "Checked by guests" badge is shown only when the server says so', () => {
        render(
            <UiLocaleProvider>
                <MemoryRouter>
                    <RoomResult roomSearchResults={[{ ...rooms[0], guestChecked: true }, { ...rooms[1], guestChecked: false }, rooms[2]]} />
                </MemoryRouter>
            </UiLocaleProvider>
        );
        expect(screen.getAllByText(/Checked by guests/)).toHaveLength(1);
    });

    test('a listing without reviews is "New" and the rating is called the town average', () => {
        render(
            <UiLocaleProvider>
                <MemoryRouter>
                    <RoomResult roomSearchResults={[{ ...rooms[0], avgRating: null, reviewCount: 0, townRating: 4.6 },
                        { ...rooms[1], avgRating: 4.2, reviewCount: 3 },
                        { ...rooms[2], avgRating: null, reviewCount: 0, townRating: null }]} />
                </MemoryRouter>
            </UiLocaleProvider>
        );
        expect(screen.getAllByText('New')).toHaveLength(2);
        expect(screen.getByText('no reviews yet · town average ★ 4.6')).toBeInTheDocument();
        expect(screen.getByText('no reviews yet')).toBeInTheDocument(); // a town without reviews has no average
        // The listing's own score sits on its photo; the town average is never shown as one.
        expect(screen.queryByTitle('4.6 / 5')).not.toBeInTheDocument();
        expect(screen.getByTitle('4.2 / 5')).toHaveTextContent('4.2');
        expect(screen.getByText('(3)')).toBeInTheDocument();
    });

    test('no dates: no request and no marks', async () => {
        renderCards(null);
        await waitFor(() => expect(screen.getAllByText('$100 / night')).toHaveLength(4));
        expect(ApiService.getPriceFairnessBatch).not.toHaveBeenCalled();
        expect(screen.queryByRole('img', { name: /usual/i })).not.toBeInTheDocument();
    });
});
