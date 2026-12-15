export const FX_CACHE_KEY = 'hb-fx-usd';
export const FX_TTL_MS = 6 * 60 * 60 * 1000;

/** Used until a live quote arrives. Not a central-bank rate. */
export const FALLBACK_USD_RATES = {
    USD: 1,
    AMD: 390,
    RUB: 95
};

const FX_ENDPOINTS = [
    'https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@latest/v1/currencies/usd.min.json',
    'https://latest.currency-api.pages.dev/v1/currencies/usd.min.json',
    'https://open.er-api.com/v6/latest/USD'
];

export function parseUsdRates(payload) {
    if (payload?.usd && typeof payload.usd === 'object') {
        return normalizeRates(payload.usd.amd ?? payload.usd.AMD, payload.usd.rub ?? payload.usd.RUB, payload.date);
    }
    if (payload?.rates && typeof payload.rates === 'object') {
        return normalizeRates(
            payload.rates.AMD ?? payload.rates.amd,
            payload.rates.RUB ?? payload.rates.rub,
            payload.time_last_update_utc || payload.date
        );
    }
    return null;
}

/**
 * Free third-party feeds (one is an unpinned "@latest" npm package). A quote far outside these
 * bands is a broken or tampered feed, not the market: keep the fallback instead of showing
 * prices off by 100x. Bands are wide on purpose (2026: ~390 AMD, ~90 RUB per USD).
 */
export const PLAUSIBLE_USD_RATES = {
    AMD: { min: 150, max: 1500 },
    RUB: { min: 20, max: 500 }
};

function plausible(code, value) {
    const band = PLAUSIBLE_USD_RATES[code];
    return value >= band.min && value <= band.max;
}

function normalizeRates(amd, rub, asOf) {
    const AMD = Number(amd);
    const RUB = Number(rub);
    if (!Number.isFinite(AMD) || AMD <= 0 || !Number.isFinite(RUB) || RUB <= 0) {
        return null;
    }
    if (!plausible('AMD', AMD) || !plausible('RUB', RUB)) {
        return null;
    }
    return {
        rates: { USD: 1, AMD, RUB },
        asOf: asOf ? String(asOf) : null
    };
}

export function readCachedRates(storage, now = Date.now()) {
    if (!storage) {
        return null;
    }
    try {
        const raw = storage.getItem(FX_CACHE_KEY);
        if (!raw) {
            return null;
        }
        const parsed = JSON.parse(raw);
        const rates = parsed?.rates;
        if (!rates || !Number.isFinite(Number(rates.AMD)) || !Number.isFinite(Number(rates.RUB))) {
            return null;
        }
        const savedAt = Number(parsed.savedAt) || 0;
        const stale = now - savedAt > FX_TTL_MS;
        return {
            rates: { USD: 1, AMD: Number(rates.AMD), RUB: Number(rates.RUB) },
            asOf: parsed.asOf || null,
            savedAt,
            stale
        };
    } catch (ignored) {
        return null;
    }
}

export function writeCachedRates(storage, quote, now = Date.now()) {
    if (!storage || !quote?.rates) {
        return;
    }
    try {
        storage.setItem(FX_CACHE_KEY, JSON.stringify({
            rates: quote.rates,
            asOf: quote.asOf,
            savedAt: now
        }));
    } catch (ignored) {
        /* private mode */
    }
}

async function fetchJson(url, fetchImpl, timeoutMs = 8000) {
    const controller = typeof AbortController !== 'undefined' ? new AbortController() : null;
    const timer = controller ? setTimeout(() => controller.abort(), timeoutMs) : null;
    try {
        const response = await fetchImpl(url, controller ? { signal: controller.signal } : undefined);
        if (!response?.ok) {
            throw new Error('fx http');
        }
        return await response.json();
    } finally {
        if (timer) {
            clearTimeout(timer);
        }
    }
}

export async function fetchLiveUsdRates(fetchImpl) {
    const load = typeof fetchImpl === 'function'
        ? fetchImpl
        : (typeof fetch === 'function' ? fetch : null);
    if (typeof load !== 'function') {
        return null;
    }
    for (const url of FX_ENDPOINTS) {
        try {
            const parsed = parseUsdRates(await fetchJson(url, load));
            if (parsed) {
                return parsed;
            }
        } catch (ignored) {
            /* try the next public feed */
        }
    }
    return null;
}
