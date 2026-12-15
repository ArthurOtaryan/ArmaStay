import { draftToForm, formToQuery, queryToForm } from './routeQuery';
import { fetchRoadPath } from './roadPath';
import { cancelScopes } from './MyRoutesPage';
import { secondsLeft } from './RouteCheckout';

jest.mock('../../service/ApiService', () => ({ __esModule: true, default: {} }));
jest.mock('../../context/FxRatesContext', () => ({ useMoney: () => ({ formatMoney: String }) }));
jest.mock('@stripe/react-stripe-js', () => ({ CardElement: () => null, useStripe: () => null, useElements: () => null }));

const base = { startDate: '2027-01-01', adults: 2, children: 0, budget: '', kind: '', legs: [] };

describe('route link <-> form', () => {
    test('the chat link fills the form, and the form gives the same link back', () => {
        const form = queryToForm('?start=2027-05-10&adults=3&legs=Yerevan:2,Dilijan:2,Sevan:1&budget=500&kind=HOUSE', base);
        expect(form).toMatchObject({ startDate: '2027-05-10', adults: 3, children: 0, budget: '500', kind: 'HOUSE' });
        expect(form.legs.map((leg) => [leg.place, leg.nights])).toEqual([['Yerevan', 2], ['Dilijan', 2], ['Sevan', 1]]);
        expect(formToQuery(form)).toBe('?start=2027-05-10&adults=3&legs=Yerevan:2,Dilijan:2,Sevan:1&budget=500&kind=HOUSE');
    });

    test('bad values are clamped or dropped; fewer than two stops is no route', () => {
        const form = queryToForm('?start=tomorrow&adults=99&legs=Lake_Sevan:30,Goris:0&kind=castle', base);
        expect(form.startDate).toBe('2027-01-01');
        expect(form.adults).toBe(16);
        expect(form.kind).toBe('');
        expect(form.legs.map((leg) => [leg.place, leg.nights])).toEqual([['Lake Sevan', 7], ['Goris', 1]]);
        expect(queryToForm('?legs=Yerevan:2', base)).toBeNull();
        expect(queryToForm('', base)).toBeNull();
    });

    test('a parsed draft replaces only what was understood', () => {
        const form = draftToForm({ startDate: null, adults: 3, legs: [{ place: 'Yerevan', nights: 2 }, { place: 'Gyumri', nights: null }],
            budgetTotalMax: 499.6, preferences: { propertyKind: 'house' } }, base);
        expect(form).toMatchObject({ startDate: '2027-01-01', adults: 3, budget: '500', kind: 'HOUSE' });
        expect(form.legs.map((leg) => [leg.place, leg.nights])).toEqual([['Yerevan', 2], ['Gyumri', 1]]);
    });
});

describe('road line (OSRM)', () => {
    const points = [[40.18, 44.51], [40.74, 44.86]];

    test('road geometry and drive times come back as [lat, lng] and km / minutes', async () => {
        const fetchImpl = jest.fn(() => Promise.resolve({ ok: true, json: () => Promise.resolve({
            code: 'Ok', routes: [{ geometry: { coordinates: [[44.51, 40.18], [44.7, 40.5], [44.86, 40.74]] },
                legs: [{ distance: 99600, duration: 6300 }] }] }) }));
        const result = await fetchRoadPath(points, { base: 'https://osrm.test', fetchImpl });
        expect(fetchImpl.mock.calls[0][0]).toBe('https://osrm.test/route/v1/driving/44.51000,40.18000;44.86000,40.74000?overview=full&geometries=geojson');
        expect(result.path).toEqual([[40.18, 44.51], [40.5, 44.7], [40.74, 44.86]]);
        expect(result.legs).toEqual([{ km: 100, minutes: 105 }]);
    });

    test('service down, error answer or switched off → null (the map draws straight lines)', async () => {
        expect(await fetchRoadPath(points, { base: 'https://osrm.test', fetchImpl: () => Promise.reject(new Error('offline')) })).toBeNull();
        expect(await fetchRoadPath(points, { base: 'https://osrm.test', fetchImpl: () => Promise.resolve({ ok: false }) })).toBeNull();
        expect(await fetchRoadPath(points, { base: 'https://osrm.test',
            fetchImpl: () => Promise.resolve({ ok: true, json: () => Promise.resolve({ code: 'NoRoute' }) }) })).toBeNull();
        const never = jest.fn();
        expect(await fetchRoadPath(points, { base: '', fetchImpl: never })).toBeNull();
        expect(never).not.toHaveBeenCalled();
    });

    test('a slow service is cut off by the timeout', async () => {
        const fetchImpl = (url, { signal }) => new Promise((resolve, reject) => {
            signal.addEventListener('abort', () => reject(new Error('aborted')));
        });
        expect(await fetchRoadPath(points, { base: 'https://osrm.test', fetchImpl, timeoutMs: 20 })).toBeNull();
    });
});

describe('route booking helpers', () => {
    test('cancel buttons: whole route always, first/last only while more than one stay is left', () => {
        const legs = (statuses) => statuses.map((status, i) => ({ seq: i + 1, status }));
        expect(cancelScopes({ status: 'CONFIRMED', legs: legs(['CONFIRMED', 'CONFIRMED', 'CONFIRMED']) }).map((s) => s.scope))
            .toEqual(['ALL', 'FIRST', 'LAST']);
        expect(cancelScopes({ status: 'CONFIRMED', legs: legs(['CANCELLED', 'CONFIRMED', 'CANCELLED']) }).map((s) => s.scope))
            .toEqual(['ALL']);
        expect(cancelScopes({ status: 'HOLDING', legs: legs(['HELD', 'HELD']) })).toEqual([]);
    });

    test('hold timer counts down to zero and never below', () => {
        const now = Date.parse('2027-05-01T12:00:00');
        expect(secondsLeft('2027-05-01T12:14:00', now)).toBe(840);
        expect(secondsLeft('2027-05-01T11:59:00', now)).toBe(0);
        expect(secondsLeft(null, now)).toBeNull();
    });
});

describe('town phrase in the rollback message', () => {
    const { inTown } = jest.requireActual('./routeQuery');
    test('ru uses the locative, hy the -ում ending, en "in"', () => {
        expect(inTown('Dilijan', 'Дилижан', 'ru')).toBe('в Дилижане');
        expect(inTown('Martuni', 'Мартуни', 'ru')).toBe('в Мартуни');
        expect(inTown('Dilijan', 'Դիլիջան', 'hy')).toBe('Դիլիջանում');
        expect(inTown('Dilijan', 'Dilijan', 'en')).toBe('in Dilijan');
    });
});
