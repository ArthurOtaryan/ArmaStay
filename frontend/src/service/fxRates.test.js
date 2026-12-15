import { parseUsdRates, readCachedRates, writeCachedRates, FX_CACHE_KEY, fetchLiveUsdRates } from './fxRates';

describe('fx rates', () => {
    test('parses jsdelivr currency-api payloads', () => {
        const parsed = parseUsdRates({ date: '2026-09-24', usd: { amd: 387.5, rub: 92.25 } });
        expect(parsed.rates.AMD).toBe(387.5);
        expect(parsed.rates.RUB).toBe(92.25);
        expect(parsed.asOf).toBe('2026-09-24');
    });

    test('parses open.er-api payloads', () => {
        const parsed = parseUsdRates({ rates: { AMD: 388, RUB: 91, USD: 1 }, time_last_update_utc: 'Wed' });
        expect(parsed.rates.AMD).toBe(388);
        expect(parsed.rates.RUB).toBe(91);
    });

    test('rejects incomplete quotes', () => {
        expect(parseUsdRates({ usd: { amd: 0, rub: 90 } })).toBeNull();
        // A feed that says 1 AMD = 1 USD (or 1e6) is broken, not a market move.
        expect(parseUsdRates({ usd: { amd: 1, rub: 90 } })).toBeNull();
        expect(parseUsdRates({ rates: { AMD: 1000000, RUB: 90 } })).toBeNull();
        expect(parseUsdRates({})).toBeNull();
    });

    test('reads and writes localStorage cache', () => {
        const store = {};
        const storage = {
            getItem: (key) => store[key] || null,
            setItem: (key, value) => { store[key] = value; }
        };
        writeCachedRates(storage, { rates: { USD: 1, AMD: 400, RUB: 80 }, asOf: 'today' }, 1_000);
        const cached = readCachedRates(storage, 1_000);
        expect(cached.rates.AMD).toBe(400);
        expect(cached.stale).toBe(false);
        expect(store[FX_CACHE_KEY]).toContain('400');
    });

    test('fetchLiveUsdRates uses the first healthy endpoint', async () => {
        const fetchImpl = jest.fn()
            .mockResolvedValueOnce({ ok: false })
            .mockResolvedValueOnce({
                ok: true,
                json: async () => ({ usd: { amd: 401, rub: 88 } })
            });
        const live = await fetchLiveUsdRates(fetchImpl);
        expect(live.rates.AMD).toBe(401);
        expect(live.rates.RUB).toBe(88);
        expect(fetchImpl).toHaveBeenCalledTimes(2);
    });
});
