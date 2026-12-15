import React, { useCallback, useEffect, useState } from 'react';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import { ErrorBoundary } from './ErrorBoundary';
import '../../styles/block-state.css';

/** Grey lines while a block loads. */
export const BlockSkeleton = ({ lines = 3 }) => {
    const { t } = useUiLocale();
    return (
        <div className="block-skeleton" role="status" aria-label={t(COPY.common.loading)}>
            {Array.from({ length: lines }, (_, index) => <span key={index} className="hb-skeleton" aria-hidden="true" />)}
        </div>
    );
};

export const BlockError = ({ title, onRetry }) => {
    const { t } = useUiLocale();
    return (
        <div className="block-error" role="alert">
            <p>{title}</p>
            {onRetry && <button type="button" onClick={onRetry}>{t(COPY.common.retry)}</button>}
        </div>
    );
};

const CrashedBlock = () => {
    const { t } = useUiLocale();
    return <BlockError title={t(COPY.common.blockCrash)} />;
};

/** A render error in one block leaves the rest of the page working. A new resetKey tries the block again. */
export const BlockBoundary = ({ children, resetKey }) => (
    <ErrorBoundary key={resetKey} fallback={<CrashedBlock />}>{children}</ErrorBoundary>
);

/** Turned off, nothing here, or a request that cannot be answered (for example, past dates): retrying will not help. */
const NO_DATA = new Set([400, 404]);

/**
 * Loads the data of one block. `request` must be stable (useCallback) or null when there is nothing to load.
 * state: idle | loading | ready | failed.
 */
export const useBlockData = (request) => {
    const [result, setResult] = useState({ request: null, data: null, state: 'idle' });
    const [attempt, setAttempt] = useState(0);

    useEffect(() => {
        if (!request) {
            setResult({ request: null, data: null, state: 'idle' });
            return undefined;
        }
        let cancelled = false;
        const finish = (data, state) => !cancelled && setResult({ request, data, state });
        setResult({ request, data: null, state: 'loading' });
        // Promise.resolve: a missing or stubbed API call simply means no data.
        Promise.resolve(request())
            .then((response) => finish(response?.data || null, 'ready'))
            .catch((error) => finish(null, NO_DATA.has(error.response?.status) ? 'ready' : 'failed'));
        return () => {
            cancelled = true;
        };
    }, [request, attempt]);

    const retry = useCallback(() => setAttempt((current) => current + 1), []);
    // Never show the data of the previous listing or dates, not even for one render.
    const current = result.request === request ? result : { data: null, state: request ? 'loading' : 'idle' };
    return { data: current.data, state: current.state, retry };
};
