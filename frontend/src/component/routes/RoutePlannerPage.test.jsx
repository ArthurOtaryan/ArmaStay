import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import RoutePlannerPage, { addDays, isoDay, toRequest } from './RoutePlannerPage';
import ApiService from '../../service/ApiService';
import { UiLocaleProvider } from '../../context/UiLocaleContext';
import { fetchRoadPath } from './roadPath';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: { planRoute: jest.fn(), getCities: jest.fn(), isAuthenticated: jest.fn(() => false), bookRoute: jest.fn(), getRouteDemo: jest.fn(),
        parseRoute: jest.fn() }
}));

jest.mock('../../context/FxRatesContext', () => ({
    useMoney: () => ({ formatMoney: (value) => `$${Number(value).toFixed(0)}` })
}));

jest.mock('./RouteMap', () => ({ legs }) => (
    <div data-testid="route-map">{legs.map((leg) => leg.seq).join('-')}</div>
));

jest.mock('./roadPath', () => ({ fetchRoadPath: jest.fn(() => Promise.resolve(null)) }));

jest.mock('./RouteCheckout', () => ({ route }) => <div data-testid="route-checkout">held {route.id}</div>);

const leg = (seq, place, title, price, roomId) => ({
    seq, place, title, price, roomId, checkIn: '2027-05-10', checkOut: '2027-05-12', nights: 2,
    latitude: 40 + seq / 10, longitude: 44.5, rating: 4.5, kmFromPrevious: seq > 1 ? 80 : null, photoUrl: null
});

const plan = {
    variants: [
        { rank: 1, totalPrice: 227, averageRating: 4.5, extraKm: 1, cost: 250, reasons: ['best_balance', 'cheapest'],
          legs: [leg(1, 'Yerevan', 'Saryan Balcony Flat', 88, 11), leg(2, 'Dilijan', 'Pine Forest Cabin', 80, 12)] },
        { rank: 2, totalPrice: 261, averageRating: 4.8, extraKm: 0, cost: 270, reasons: ['top_rated'],
          legs: [leg(1, 'Yerevan', 'Cascade Steps Flat', 120, 13), leg(2, 'Dilijan', 'Pine Forest Cabin', 80, 12)] }
    ],
    problems: [], missing: [], overBudget: false
};

const renderPage = (entry = '/route') => render(
    <UiLocaleProvider>
        <MemoryRouter initialEntries={[entry]}><RoutePlannerPage /></MemoryRouter>
    </UiLocaleProvider>
);

describe('route planner page', () => {
    beforeEach(() => {
        ApiService.getCities.mockResolvedValue(['Yerevan', 'Dilijan', 'Sevan', 'Ijevan']);
        ApiService.planRoute.mockResolvedValue({ data: plan });
        ApiService.isAuthenticated.mockReturnValue(false);
        ApiService.getRouteDemo.mockResolvedValue({ data: { takeMiddle: false } });
        fetchRoadPath.mockResolvedValue(null);
    });

    test('date helpers and the request sent to the server', () => {
        expect(isoDay(1, new Date(2026, 11, 31))).toBe('2027-01-01');
        expect(addDays('2027-05-10', 5)).toBe('2027-05-15');
        expect(toRequest({ startDate: '2027-05-10', adults: '3', children: '', budget: '500', kind: 'HOUSE',
            legs: [{ place: 'Yerevan', nights: 2 }, { place: '', nights: 1 }] }))
            .toEqual({ startDate: '2027-05-10', adults: 3, children: 0, budgetTotalMax: 500,
                legs: [{ place: 'Yerevan', nights: 2 }, { place: null, nights: 1 }],
                preferences: { propertyKind: 'HOUSE', minRating: null } });
    });

    test('plans the default route and shows the variants, legs, total and reasons', async () => {
        renderPage();
        expect(screen.getAllByRole('listitem').length).toBeGreaterThanOrEqual(3);
        fireEvent.click(screen.getByRole('button', { name: /find routes|подобрать|գտնել/i }));

        await waitFor(() => expect(ApiService.planRoute).toHaveBeenCalled());
        const sent = ApiService.planRoute.mock.calls[0][0];
        expect(sent.legs.map((item) => item.place)).toEqual(['Yerevan', 'Dilijan', 'Sevan']);
        expect(sent.legs.map((item) => item.nights)).toEqual([2, 2, 1]);

        expect(await screen.findByText('Saryan Balcony Flat')).toBeInTheDocument();
        expect(screen.getByTestId('route-map')).toHaveTextContent('1-2');
        expect(screen.getAllByText('$227').length).toBeGreaterThan(0);
        expect(screen.getByText(/best balance/i)).toBeInTheDocument();

        fireEvent.click(screen.getByRole('tab', { name: /option 2/i }));
        expect(screen.getByText('Cascade Steps Flat')).toBeInTheDocument();
        expect(screen.getByText(/highest rated/i)).toBeInTheDocument();
    });

    test('stops can be added, moved and removed, nights stay within 1 to 7', () => {
        renderPage();
        fireEvent.click(screen.getByRole('button', { name: /add stop/i }));
        expect(screen.getAllByRole('combobox', { name: /town/i })).toHaveLength(4);
        fireEvent.click(screen.getAllByRole('button', { name: /remove stop/i })[3]);
        expect(screen.getAllByRole('combobox', { name: /town/i })).toHaveLength(3);

        fireEvent.click(screen.getAllByRole('button', { name: /move down/i })[0]);
        expect(screen.getAllByRole('combobox', { name: /town/i })[0]).toHaveValue('Dilijan');
        const fewer = screen.getAllByRole('button', { name: /one night less/i })[2];
        expect(fewer).toBeDisabled();
    });

    test('a leg with nothing free offers the nearby town and a date shift that re-plan', async () => {
        ApiService.planRoute.mockResolvedValueOnce({ data: { variants: [], problems: [], overBudget: false,
            missing: [{ seq: 2, place: 'Dilijan', checkIn: '2027-05-12', checkOut: '2027-05-14',
                nearbyTowns: ['Ijevan'], shiftDays: [1] }] } });
        renderPage();
        fireEvent.click(screen.getByRole('button', { name: /find routes/i }));

        const tryTown = await screen.findByRole('button', { name: /try ijevan/i });
        expect(screen.getByRole('button', { name: /a day later/i })).toBeInTheDocument();
        fireEvent.click(tryTown);
        await waitFor(() => expect(ApiService.planRoute).toHaveBeenCalledTimes(2));
        expect(ApiService.planRoute.mock.calls[1][0].legs[1].place).toBe('Ijevan');
    });

    test('problems from the server are shown as readable sentences', async () => {
        ApiService.planRoute.mockRejectedValueOnce({ response: { data: { data: {
            variants: [], missing: [], overBudget: false, problems: ['legs_count', 'leg_1_place_missing'] } } } });
        renderPage();
        fireEvent.click(screen.getByRole('button', { name: /find routes/i }));
        expect(await screen.findByText(/2 to 6 stops/i)).toBeInTheDocument();
        expect(screen.getByText(/each needs a town/i)).toBeInTheDocument();
    });
    test('a link from the chat fills the form and plans straight away', async () => {
        renderPage('/route?start=2027-05-10&adults=3&legs=Yerevan:2,Dilijan:2,Sevan:1&budget=500&kind=HOUSE');
        await waitFor(() => expect(ApiService.planRoute).toHaveBeenCalled());
        const sent = ApiService.planRoute.mock.calls[0][0];
        expect(sent).toMatchObject({ startDate: '2027-05-10', adults: 3, budgetTotalMax: 500,
            preferences: { propertyKind: 'HOUSE', minRating: null } });
        expect(sent.legs).toEqual([{ place: 'Yerevan', nights: 2 }, { place: 'Dilijan', nights: 2 }, { place: 'Sevan', nights: 1 }]);
        expect(await screen.findByText('Saryan Balcony Flat')).toBeInTheDocument();
    });

    test('booking the whole route: held → checkout; a taken stay → nothing charged and plan again', async () => {
        ApiService.isAuthenticated.mockReturnValue(true);
        renderPage();
        fireEvent.click(screen.getByRole('button', { name: /find routes/i }));
        await screen.findByText('Saryan Balcony Flat');

        ApiService.bookRoute.mockRejectedValueOnce({ response: { status: 409, data: { data: {
            id: 7, status: 'FAILED', failedLegSeq: 2,
            legs: [{ seq: 1, place: 'Yerevan', title: 'Saryan Balcony Flat' }, { seq: 2, place: 'Dilijan', title: 'Pine Forest Cabin' }]
        } } } });
        fireEvent.click(screen.getByRole('button', { name: /book the whole route/i }));
        expect(await screen.findByText(/The room in Dilijan was taken.*no money was charged/i)).toBeInTheDocument();
        expect(ApiService.bookRoute.mock.calls[0][1]).toEqual([11, 12]);

        fireEvent.click(screen.getByRole('button', { name: /plan again/i }));
        await waitFor(() => expect(ApiService.planRoute).toHaveBeenCalledTimes(2));
        await screen.findByRole('button', { name: /book the whole route/i });

        ApiService.bookRoute.mockResolvedValueOnce({ data: { id: 8, status: 'HOLDING', legs: [] } });
        fireEvent.click(screen.getByRole('button', { name: /book the whole route/i }));
        expect(await screen.findByTestId('route-checkout')).toHaveTextContent('held 8');
    });

    test('describing the trip in words fills the form; without sign-in it asks to sign in', async () => {
        renderPage();
        const box = screen.getByLabelText(/describe the trip/i);
        fireEvent.change(box, { target: { value: 'Yerevan 2 nights then Gyumri 3' } });
        fireEvent.click(screen.getByRole('button', { name: /fill the form/i }));
        expect(await screen.findByText(/sign in to fill the form/i)).toBeInTheDocument();
        expect(ApiService.parseRoute).not.toHaveBeenCalled();

        ApiService.isAuthenticated.mockReturnValue(true);
        ApiService.parseRoute.mockResolvedValueOnce({ data: { request: { startDate: null, adults: 2, children: 0,
            legs: [{ place: 'Yerevan', nights: 2 }, { place: 'Gyumri', nights: 3 }] }, questions: ['start_date_missing'] } });
        fireEvent.click(screen.getByRole('button', { name: /fill the form/i }));
        await waitFor(() => expect(screen.getAllByRole('combobox', { name: /town/i })).toHaveLength(2));
        expect(screen.getAllByText(/^3 nights$/i).length).toBeGreaterThan(0);
        expect(ApiService.planRoute).not.toHaveBeenCalled(); // a question is open: the guest checks first
    });
});
