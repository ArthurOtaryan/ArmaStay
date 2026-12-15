import React, { createContext, useContext, useEffect, useMemo, useState } from 'react';
import { DEFAULT_UI_LOCALE, UI_LOCALE_KEY, UI_LOCALES, t as translate } from '../constants/uiLocale';

const UiLocaleContext = createContext({
    locale: DEFAULT_UI_LOCALE,
    setLocale: () => {},
    t: (entry, ...args) => translate(entry, DEFAULT_UI_LOCALE, ...args)
});

export function UiLocaleProvider({ children }) {
    const [locale, setLocaleState] = useState(() => {
        try {
            const stored = window.localStorage.getItem(UI_LOCALE_KEY);
            if (UI_LOCALES.includes(stored)) {
                return stored;
            }
        } catch (ignored) {
            /* private mode */
        }
        return DEFAULT_UI_LOCALE;
    });

    useEffect(() => {
        try {
            window.localStorage.setItem(UI_LOCALE_KEY, locale);
        } catch (ignored) {
            /* private mode */
        }
        document.documentElement.lang = locale;
    }, [locale]);

    const value = useMemo(() => ({
        locale,
        setLocale: (next) => {
            if (UI_LOCALES.includes(next)) {
                setLocaleState(next);
            }
        },
        t: (entry, ...args) => translate(entry, locale, ...args)
    }), [locale]);

    return (
        <UiLocaleContext.Provider value={value}>
            {children}
        </UiLocaleContext.Provider>
    );
}

export function useUiLocale() {
    return useContext(UiLocaleContext);
}
