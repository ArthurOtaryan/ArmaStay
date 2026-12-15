import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import TripSuggestPanel from './TripSuggestPanel';
import ApiService from '../../service/ApiService';
import { UiLocaleProvider } from '../../context/UiLocaleContext';
import { formToQuery, loopPoints, queryToForm, TOWN_CENTERS } from './routeQuery';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: { suggestTripText: jest.fn(), isAuthenticated: jest.fn(() => true) }
}));

jest.mock('../../context/FxRatesContext', () => ({
    useMoney: () => ({ formatMoney: (value) => `$${Number(value).toFixed(0)}` })
}));

const place = (id, en) => ({ id, name: { en, ru: en, hy: en }, description: { en: `About ${en}.`, ru: `О ${en}.`, hy: en },
    tags: ['NATURE'], interest: 5, reviewed: false });

const stop = (seq, town, nights, places, events = []) => ({
    seq, town, nights, checkIn: '2027-06-05', checkOut: '2027-06-07', hoursFromPrevious: 1.7, latitude: 40, longitude: 44,
    places, price: 100 * nights, roomId: seq, roomTitle: `Stay ${town}`, events
});

const answer = {
    request: { interests: ['NATURE', 'MONASTERY'] },
    problems: [],
    season: 'SUMMER',
    closedSkipped: [],
    start: 'Yerevan',
    finish: 'Yerevan',
    variants: [
        { profile: 'BALANCED', value: 30, totalInterest: 20, interestMatch: 1, totalHours: 6, maxHopHours: 2.6, hoursToFinish: 0.4,
          extraNights: false, price: 1300, overBudget: true, noLodging: [],
          shorter: { droppedTowns: ['Jermuk'], towns: ['Dilijan', 'Yerevan'], nights: 8, price: 1100,
              routeLink: '/route?start=2027-06-05&adults=2&legs=Dilijan:3,Yerevan:5&budget=1200&from=Yerevan&to=Yerevan' },
          routeLink: '/route?start=2027-06-05&adults=2&legs=Jermuk:2,Dilijan:3,Yerevan:5&budget=1200&from=Yerevan&to=Yerevan',
          stops: [stop(1, 'Jermuk', 2, [place('noravank', 'Noravank')]),
              stop(2, 'Dilijan', 3, [place('haghartsin', 'Haghartsin')],
                  [{ id: 7, title: 'Dilijan Chamber Music Days', startsOn: '2027-06-08', endsOn: '2027-06-10', city: 'Dilijan' }]),
              stop(3, 'Yerevan', 5, [place('garni_geghard', 'Garni and Geghard')])] },
        { profile: 'NATURE', value: 28, totalInterest: 19, interestMatch: 0.9, totalHours: 6, maxHopHours: 2.6, hoursToFinish: 0.4,
          extraNights: false, price: null, overBudget: false, noLodging: ['Sevan'], shorter: null,
          routeLink: '/route?start=2027-06-05&adults=2&legs=Sevan:5,Yerevan:5&from=Yerevan&to=Yerevan',
          stops: [stop(1, 'Sevan', 5, [place('sevan_shore', 'Lake Sevan shore')]), stop(2, 'Yerevan', 5, [place('yerevan', 'Yerevan')])] }
    ]
};

const base = { startDate: '2027-01-01', adults: 2, children: 0, budget: '', kind: '', legs: [] };

describe('trip suggestions', () => {
    beforeEach(() => {
        ApiService.isAuthenticated.mockReturnValue(true);
    });

    test('the link of a suggested trip keeps its start and finish, and the map gets a loop', () => {
        const form = queryToForm('?start=2027-06-05&adults=2&legs=Jermuk:2,Dilijan:3&from=Yerevan&to=Yerevan', base);
        expect(form).toMatchObject({ from: 'Yerevan', to: 'Yerevan' });
        expect(formToQuery(form)).toBe('?start=2027-06-05&adults=2&legs=Jermuk:2,Dilijan:3&from=Yerevan&to=Yerevan');
        expect(queryToForm('?legs=Jermuk:2,Dilijan:3&from=Atlantis', base).from).toBe('');
        const points = loopPoints([{ latitude: 1, longitude: 2 }, { latitude: 3, longitude: 4 }], 'Yerevan', 'Yerevan');
        expect(points).toEqual([TOWN_CENTERS.Yerevan, [1, 2], [3, 4], TOWN_CENTERS.Yerevan]);
        expect(loopPoints([{ latitude: 1, longitude: 2 }], '', '')).toEqual([[1, 2]]);
    });

    test('shows stops with nights, places, events, price, the honest budget note, and opens a trip on the map', async () => {
        ApiService.suggestTripText.mockResolvedValue({ data: answer });
        const onChoose = jest.fn();
        render(<UiLocaleProvider><TripSuggestPanel baseForm={base} onChoose={onChoose} /></UiLocaleProvider>);
        fireEvent.change(screen.getByRole('textbox'), { target: { value: '11 days from 5 June, nature and monasteries, two of us, up to $1200' } });
        fireEvent.click(screen.getByRole('button', { name: /suggest a trip/i }));
        await waitFor(() => expect(screen.getByText('Balanced')).toBeInTheDocument());
        expect(ApiService.suggestTripText).toHaveBeenCalledWith('11 days from 5 June, nature and monasteries, two of us, up to $1200');
        expect(screen.getByText('Noravank')).toBeInTheDocument();
        expect(screen.getByText(/Dilijan Chamber Music Days/)).toBeInTheDocument();
        expect(screen.getByText(/Over your budget: the cheapest stays cost \$1300/)).toBeInTheDocument();
        expect(screen.getByText(/Without Jermuk: 8 nights for \$1100/)).toBeInTheDocument();
        expect(screen.getByText(/Nothing free in Sevan/)).toBeInTheDocument();
        expect(screen.getByText(/waiting for a check/)).toBeInTheDocument();

        fireEvent.click(screen.getAllByRole('button', { name: /open on the map/i })[0]);
        expect(onChoose).toHaveBeenCalledTimes(1);
        const [form, search] = onChoose.mock.calls[0];
        expect(form.legs.map((leg) => `${leg.place}:${leg.nights}`)).toEqual(['Jermuk:2', 'Dilijan:3', 'Yerevan:5']);
        expect(form).toMatchObject({ startDate: '2027-06-05', budget: '1200', from: 'Yerevan', to: 'Yerevan' });
        expect(search).toContain('legs=Jermuk:2,Dilijan:3,Yerevan:5');

        fireEvent.click(screen.getByRole('button', { name: /open the shorter one/i }));
        expect(onChoose.mock.calls[1][0].legs).toHaveLength(2);
    });

    test('signed out: asks to sign in and calls nothing', () => {
        ApiService.isAuthenticated.mockReturnValue(false);
        ApiService.suggestTripText.mockClear();
        render(<UiLocaleProvider><TripSuggestPanel baseForm={base} onChoose={jest.fn()} /></UiLocaleProvider>);
        fireEvent.change(screen.getByRole('textbox'), { target: { value: '5 days' } });
        fireEvent.click(screen.getByRole('button', { name: /suggest a trip/i }));
        expect(screen.getByText(/sign in to describe/i)).toBeInTheDocument();
        expect(ApiService.suggestTripText).not.toHaveBeenCalled();
    });
});
