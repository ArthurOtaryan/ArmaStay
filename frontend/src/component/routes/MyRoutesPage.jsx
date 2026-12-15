import React, { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import ApiService from '../../service/ApiService';
import { COPY } from '../../constants/uiCopy';
import { labelCity } from '../../constants/geoLabels';
import { useUiLocale } from '../../context/UiLocaleContext';
import { useMoney } from '../../context/FxRatesContext';
import '../../styles/routes.css';

const SCOPES = [
    { scope: 'ALL', label: COPY.routes.cancelAll },
    { scope: 'FIRST', label: COPY.routes.cancelFirst },
    { scope: 'LAST', label: COPY.routes.cancelLast },
];

/** Which cancel buttons a confirmed route offers: whole route, and first/last stay while more than one stay is left. */
export function cancelScopes(route) {
    if (route.status !== 'CONFIRMED') {
        return [];
    }
    const open = route.legs.filter((leg) => leg.status === 'CONFIRMED');
    return open.length > 1 ? SCOPES : SCOPES.slice(0, 1);
}

/** The server's reason in the page's language; null = show the server's text. */
export function failureCopy(reason) {
    const leg = /^Leg (\d+):/.exec(reason || '');
    if (leg) {
        return [COPY.routes.legFailed, Number(leg[1])];
    }
    return /without payment|did not arrive in time/.test(reason || '') ? [COPY.routes.notPaidInTime] : null;
}

const RouteCard = ({ route, onChanged }) => {
    const { t, locale } = useUiLocale();
    const { formatMoney } = useMoney();
    const [quote, setQuote] = useState(null);
    const [busy, setBusy] = useState(false);
    const [message, setMessage] = useState('');

    const askQuote = async (scope) => {
        setBusy(true);
        setMessage('');
        try {
            const response = await ApiService.routeCancelQuote(route.id, scope);
            setQuote({ scope, ...response.data });
        } catch (error) {
            setMessage(error.response?.data?.message || t(COPY.routes.failed));
        } finally {
            setBusy(false);
        }
    };

    const confirmCancel = async () => {
        setBusy(true);
        try {
            const response = await ApiService.cancelRoute(route.id, quote.scope, quote.legs?.map((leg) => leg.seq));
            setMessage(t(COPY.routes.cancelled, formatMoney(response.data?.refund ?? 0)));
            setQuote(null);
            onChanged();
        } catch (error) {
            setMessage(error.response?.data?.message || t(COPY.routes.failed));
        } finally {
            setBusy(false);
        }
    };

    const status = COPY.routes.routeStatus[route.status];
    const failure = failureCopy(route.failureReason);
    return (
        <article className={`route-card-item route-card-item--${route.status.toLowerCase()}`}>
            <header>
                <strong>{route.legs.map((leg) => labelCity(leg.place, locale)).join(' → ')}</strong>
                <span className="route-status">{status ? t(status) : route.status}</span>
            </header>
            <ol className="route-checkout-legs">
                {route.legs.map((leg) => (
                    <li key={leg.seq} className={leg.status === 'CANCELLED' || leg.status === 'RELEASED' ? 'is-off' : ''}>
                        <span>
                            {leg.seq}. <Link to={`/room-details-book/${leg.roomId}`}>{leg.title}</Link> · {leg.checkIn} → {leg.checkOut}
                            {leg.bookingCode && <> · <code>{leg.bookingCode}</code></>}
                        </span>
                        <strong>{formatMoney(leg.priceTotal)}</strong>
                    </li>
                ))}
            </ol>
            <p className="route-card-total">{t(COPY.routes.total)}: <strong>{formatMoney(route.totalPrice)}</strong></p>
            {route.failureReason && <p className="route-note">{failure ? t(...failure) : route.failureReason}</p>}
            {cancelScopes(route).length > 0 && !quote && (
                <div className="route-suggestions">
                    {cancelScopes(route).map(({ scope, label }) => (
                        <button key={scope} type="button" className="ghost-btn" disabled={busy} onClick={() => askQuote(scope)}>{t(label)}</button>
                    ))}
                </div>
            )}
            {cancelScopes(route).length > 1 && !quote && <p className="route-note">{t(COPY.routes.cancelWhy)}</p>}
            {quote && (
                <div className="route-notice">
                    <p>{t(COPY.routes.refundQuote, formatMoney(quote.refund ?? 0))}</p>
                    <div className="route-suggestions">
                        <button type="button" className="hotel-action-button" disabled={busy} onClick={confirmCancel}>{t(COPY.routes.confirmCancel)}</button>
                        <button type="button" className="ghost-btn" disabled={busy} onClick={() => setQuote(null)}>{t(COPY.routes.keep)}</button>
                    </div>
                </div>
            )}
            {message && <p className="route-note" role="status">{message}</p>}
        </article>
    );
};

const MyRoutesPage = () => {
    const { t } = useUiLocale();
    const [routes, setRoutes] = useState(null);
    const [error, setError] = useState('');

    const load = useCallback(() => {
        ApiService.getMyRoutes()
            .then((response) => setRoutes(response.data || []))
            .catch(() => setError(t(COPY.routes.failed)));
    }, [t]);

    useEffect(() => {
        load();
    }, [load]);

    return (
        <div className="route-page">
            <header className="route-head">
                <h1>{t(COPY.routes.myRoutes)}</h1>
                <Link to="/route" className="ghost-btn">{t(COPY.routes.planNew)}</Link>
            </header>
            {error && <p className="error-message" role="alert">{error}</p>}
            {routes && routes.length === 0 && <p>{t(COPY.routes.myRoutesEmpty)}</p>}
            <div className="route-card-list">
                {(routes || []).map((route) => <RouteCard key={route.id} route={route} onChanged={load} />)}
            </div>
        </div>
    );
};

export default MyRoutesPage;
