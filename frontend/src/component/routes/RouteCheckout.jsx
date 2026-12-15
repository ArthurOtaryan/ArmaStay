import React, { useEffect, useState } from 'react';
import { CardElement, useElements, useStripe } from '@stripe/react-stripe-js';
import ApiService from '../../service/ApiService';
import { COPY } from '../../constants/uiCopy';
import { labelCity } from '../../constants/geoLabels';
import { useUiLocale } from '../../context/UiLocaleContext';
import { useMoney } from '../../context/FxRatesContext';

const CARD_OPTIONS = {
    style: {
        base: { fontSize: '15px', color: '#2b2118', fontFamily: 'Outfit, sans-serif', '::placeholder': { color: '#7a6a5c' } },
        invalid: { color: '#b8432f' },
    },
    hidePostalCode: true,
};

/** Seconds left until the server's hold expiry (LocalDateTime in the server's zone, read as local time). */
export function secondsLeft(holdExpiresAt, now = Date.now()) {
    if (!holdExpiresAt) {
        return null;
    }
    const until = Date.parse(holdExpiresAt);
    return Number.isFinite(until) ? Math.max(0, Math.round((until - now) / 1000)) : null;
}

const clock = (seconds) => `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, '0')}`;

/**
 * Every leg is held (HOLDING): one card payment for the whole route. Success → onBooked(route); a stay that cannot be
 * confirmed after payment → the server refunds everything and onFailed(message).
 */
const RouteCheckout = ({ route, onBooked, onFailed }) => {
    const { t, locale } = useUiLocale();
    const { formatMoney } = useMoney();
    const stripe = useStripe();
    const elements = useElements();
    const [left, setLeft] = useState(() => secondsLeft(route.holdExpiresAt));
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState('');

    useEffect(() => {
        const timer = setInterval(() => setLeft(secondsLeft(route.holdExpiresAt)), 1000);
        return () => clearInterval(timer);
    }, [route.holdExpiresAt]);

    const pay = async (event) => {
        event.preventDefault();
        if (!stripe || !elements) {
            setError(t(COPY.routes.paymentOff));
            return;
        }
        setBusy(true);
        setError('');
        try {
            const session = await ApiService.payRoute(route.id);
            const { clientSecret, paymentIntentId } = session.data || {};
            if (!clientSecret) {
                setError(session.message || t(COPY.routes.paymentOff));
                return;
            }
            const { error: stripeError, paymentIntent } = await stripe.confirmCardPayment(clientSecret, {
                payment_method: { card: elements.getElement(CardElement) },
            });
            if (stripeError || paymentIntent?.status !== 'succeeded') {
                setError(stripeError?.message || t(COPY.routes.paymentFailed));
                return;
            }
            await ApiService.confirmRoute(route.id, paymentIntent.id || paymentIntentId);
            const fresh = await ApiService.getRoute(route.id);
            onBooked(fresh.data || route);
        } catch (requestError) {
            const status = requestError.response?.status;
            if (status === 409) {
                onFailed(requestError.response?.data?.message?.includes('refunded') ? t(COPY.routes.refunded) : t(COPY.routes.failedRoute));
            } else {
                setError(requestError.response?.data?.message || t(COPY.routes.paymentFailed));
            }
        } finally {
            setBusy(false);
        }
    };

    const expired = left === 0;
    return (
        <form className="route-checkout" onSubmit={pay}>
            <h3><i className="fas fa-lock" aria-hidden="true"></i> {t(COPY.routes.heldTitle)}</h3>
            <ol className="route-checkout-legs">
                {route.legs.map((leg) => (
                    <li key={leg.seq}>
                        <span>{leg.seq}. {leg.title} · {labelCity(leg.place, locale)} · {leg.checkIn} → {leg.checkOut}</span>
                        <strong>{formatMoney(leg.priceTotal)}</strong>
                    </li>
                ))}
            </ol>
            {left != null && (
                <p className={`route-timer${left < 120 ? ' is-urgent' : ''}`} role="timer" aria-live="off">
                    <i className="fas fa-hourglass-half" aria-hidden="true"></i> {clock(left)} · {t(COPY.routes.heldUntil, Math.ceil(left / 60))}
                </p>
            )}
            <label className="route-card">
                <span>{t(COPY.routes.card)}</span>
                <CardElement options={CARD_OPTIONS} />
            </label>
            {error && <p className="error-message" role="alert">{error}</p>}
            <button type="submit" className="hotel-action-button" disabled={busy || expired || !stripe}>
                {busy ? t(COPY.routes.paying) : t(COPY.routes.payAll, formatMoney(route.totalPrice))}
            </button>
        </form>
    );
};

export default RouteCheckout;
