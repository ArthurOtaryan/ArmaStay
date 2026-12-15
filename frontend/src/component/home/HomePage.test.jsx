import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { HOME_REASONS } from '../../constants/homeReasons';
import { takeChatDraft } from '../../service/chatDraft';
import ApiService from '../../service/ApiService';
import HomePage from './HomePage';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: {
        searchRooms: jest.fn().mockResolvedValue({ statusCode: 200, roomList: [] }),
        isAuthenticated: jest.fn(() => false),
        isAdmin: () => false,
        isLandlord: jest.fn(() => false)
    }
}));

jest.mock('../common/RoomSearch', () => () => <div>search</div>);
jest.mock('../common/RoomResult', () => () => <div>results</div>);

describe('HomePage honesty', () => {
    test('shows Armenia catalog, map, AI, Stripe and no fake promises', () => {
        render(
            <MemoryRouter>
                <HomePage />
            </MemoryRouter>
        );

        expect(screen.getByText(/hotel room or a house in Armenia/i)).toBeInTheDocument();
        expect(screen.getByRole('link', { name: /open map/i })).toHaveAttribute('href', '/map');
        expect(screen.getByRole('link', { name: /browse stays/i })).toHaveAttribute('href', '/rooms');
        expect(screen.getByText(/local ai assistant/i)).toBeInTheDocument();
        expect(screen.getByText(/stripe/i)).toBeInTheDocument();
        expect(screen.queryByText(/paypal/i)).not.toBeInTheDocument();
        expect(screen.queryByText(/bank transfer/i)).not.toBeInTheDocument();
        expect(screen.queryByText(/24\/7 support/i)).not.toBeInTheDocument();
        expect(screen.queryByText(/special offers/i)).not.toBeInTheDocument();
    });
});

describe('what makes ArmaStay different', () => {
    const renderHome = () => render(
        <MemoryRouter initialEntries={['/home']}>
            <Routes>
                <Route path="/home" element={<HomePage />} />
                <Route path="/chat" element={<p>chat page</p>} />
            </Routes>
        </MemoryRouter>
    );

    beforeEach(() => {
        window.sessionStorage.clear();
        // resetMocks is on in CRA: mocks lose their return values before each test.
        ApiService.searchRooms.mockResolvedValue({ statusCode: 200, roomList: [] });
        ApiService.isAuthenticated.mockReturnValue(false);
        ApiService.isLandlord.mockReturnValue(false);
    });

    test('four cards, each with a link', () => {
        renderHome();
        const links = screen.getAllByRole('link', { name: /^See it:/ });
        expect(links).toHaveLength(4);
        expect(links[0]).toHaveAttribute('href', '/rooms?sort=checked');
        expect(links[2]).toHaveAttribute('href', '/rooms?eventProtection=true');
        expect(links[3]).toHaveAttribute('href', '/route');
        const price = HOME_REASONS.find((reason) => reason.id === 'price');
        expect(price.to(new Date(2026, 11, 20))).toBe('/rooms?checkIn=2027-01-03&checkOut=2027-01-05');
        HOME_REASONS.forEach((reason) => ['en', 'ru', 'hy'].forEach((lang) => {
            expect(reason.title[lang] && reason.text[lang]).toBeTruthy();
        }));
    });

    test('the request goes to the chat without appearing in the URL', async () => {
        renderHome();
        const button = screen.getByRole('button', { name: 'Find' });
        expect(button).toBeDisabled();
        userEvent.type(screen.getByLabelText(/Describe your trip/), 'quiet flat in Yerevan');
        userEvent.click(button);
        expect(await screen.findByText('chat page')).toBeInTheDocument();
        expect(takeChatDraft()).toBe('quiet flat in Yerevan');
    });

    test('a host does not see the assistant box', () => {
        ApiService.isLandlord.mockReturnValue(true);
        renderHome();
        expect(screen.queryByLabelText(/Describe your trip/)).not.toBeInTheDocument();
    });
});

describe('destinations and numbers come from the catalog', () => {
    const { topDestinations, catalogStats } = jest.requireActual('./HomePage');
    const room = (city, extra = {}) => ({ city, roomPhotoUrl: `${city}.jpg`, reviewCount: 2, ...extra });

    test('towns with most stays first, abroad left out, best rated photo kept', () => {
        const rooms = [room('Dilijan', { roomPhotoUrl: 'best-dilijan.jpg' }), room('Yerevan'), room('Dilijan'),
            room('Hurghada'), room('Hurghada'), room('Hurghada'), room('Yerevan'), room('Yerevan')];
        const towns = topDestinations(rooms);
        expect(towns.map((town) => [town.city, town.count])).toEqual([['Yerevan', 3], ['Dilijan', 2]]);
        expect(towns[1].photo).toBe('best-dilijan.jpg');
    });

    test('counts stays, Armenian towns and reviews; nothing for an empty catalog', () => {
        expect(catalogStats([], 0)).toBeNull();
        expect(catalogStats([room('Yerevan'), room('Gyumri', { reviewCount: 5 }), room('Hurghada')], 250))
            .toEqual({ stays: 250, towns: 2, reviews: 9 });
    });
});
