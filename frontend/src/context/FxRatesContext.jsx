import React, { createContext, useContext, useEffect, useMemo, useState } from 'react';
import { FALLBACK_USD_RATES, fetchLiveUsdRates, readCachedRates, writeCachedRates } from '../service/fxRates';
import {
    convertToUsd,
    currencyForLocale,
    formatMoney as formatMoneyValue,
    formatMoneyPerMonth as formatMoneyPerMonthValue,
    formatMoneyPerNight as formatMoneyPerNightValue,
    priceCaption as priceCaptionValue
} from '../service/money';
import { useUiLocale } from './UiLocaleContext';

const FxRatesContext = createContext({
    rates: FALLBACK_USD_RATES,
    source: 'fallback',
    asOf: null
});

export function FxRatesProvider({ children }) {
    const [rates, setRates] = useState(FALLBACK_USD_RATES);
    const [source, setSource] = useState('fallback');
    const [asOf, setAsOf] = useState(null);

    useEffect(() => {
        let cancelled = false;
        const storage = typeof window !== 'undefined' ? window.localStorage : null;
        const cached = readCachedRates(storage);
        if (cached && !cancelled) {
            setRates(cached.rates);
            setSource(cached.stale ? 'fallback' : 'live');
            setAsOf(cached.asOf);
        }

        fetchLiveUsdRates().then((live) => {
            if (cancelled || !live) {
                return;
            }
            setRates(live.rates);
            setSource('live');
            setAsOf(live.asOf);
            writeCachedRates(storage, live);
        });

        return () => {
            cancelled = true;
        };
    }, []);

    const value = useMemo(() => ({ rates, source, asOf }), [rates, source, asOf]);

    return (
        <FxRatesContext.Provider value={value}>
            {children}
        </FxRatesContext.Provider>
    );
}

export function useFxRates() {
    return useContext(FxRatesContext);
}

export function useMoney() {
    const { locale } = useUiLocale();
    const { rates, source, asOf } = useFxRates();
    return useMemo(() => {
        const currency = currencyForLocale(locale);
        return {
            locale,
            rates,
            source,
            asOf,
            currency,
            formatMoney: (value) => formatMoneyValue(value, locale, rates),
            formatMoneyPerNight: (value) => formatMoneyPerNightValue(value, locale, rates),
            formatMoneyPerMonth: (value) => formatMoneyPerMonthValue(value, locale, rates),
            priceCaption: priceCaptionValue(locale, source),
            toUsd: (displayAmount) => convertToUsd(displayAmount, currency, rates)
        };
    }, [locale, rates, source, asOf]);
}
