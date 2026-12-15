import React, { useState, useEffect, useRef } from 'react';
import { useNavigate, useLocation } from 'react-router-dom';
import { CardElement, useStripe, useElements } from '@stripe/react-stripe-js';
import ApiService from '../../service/ApiService';
import BookingConfirmation from '../common/BookingConfirmation';
import { GROUP_DISCOUNT_AFTER_GUESTS, GROUP_DISCOUNT_RATE } from '../../service/stayPrice';
import {
    clearPendingCheckout,
    rememberPendingCheckout,
    releasePendingCheckout,
    scheduleReleaseIfPaymentPageClosed,
    trackPaymentPage,
    createCheckoutOnce
} from '../../service/checkoutHold';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import { useMoney } from '../../context/FxRatesContext';
import { formatUiDate } from '../../constants/uiLocale';
import CheckoutSteps from './CheckoutSteps';
import PriceTransparency from '../booking_rooms/PriceTransparency';
import { CHECKOUT_COPY } from '../../constants/checkoutCopy';
import { listingStayTitle } from '../../constants/propertyKind';
import { labelCity } from '../../constants/geoLabels';
import '../../styles/common.css';
import '../../styles/PaymentPage.css';

const DISCOUNT_PERCENT = Math.round(GROUP_DISCOUNT_RATE * 100);
// Only a test key gets the hint with Stripe's test card.
export const STRIPE_TEST_MODE = String(process.env.REACT_APP_STRIPE_PUBLIC_KEY || '').startsWith('pk_test_');

const PaymentPage = () => {
    const { t, locale } = useUiLocale();
    const { formatMoney: money, priceCaption } = useMoney();
    const stripe = useStripe();
    const elements = useElements();
    const navigate = useNavigate();
    const location = useLocation();
    const bookingData = location.state?.bookingData;
    const [clientSecret, setClientSecret] = useState('');
    const [paymentIntentId, setPaymentIntentId] = useState('');
    const [name, setName] = useState('');
    const [error, setError] = useState(null);
    const [processing, setProcessing] = useState(false);
    const [bookingSummary, setBookingSummary] = useState(null);
    const [showConfirmation, setShowConfirmation] = useState(false);
    const [confirmedBooking, setConfirmedBooking] = useState(null);
    const confirmedRef = useRef(false);

    useEffect(() => {
        const booking = bookingData;
        if (!booking?.room?.id || !booking.checkInDate || !booking.checkOutDate) {
            setError(t(COPY.payment.missing));
            return undefined;
        }

        setBookingSummary(booking);
        let cancelled = false;
        const stay = {
            roomId: booking.room.id,
            checkInDate: booking.checkInDate,
            checkOutDate: booking.checkOutDate,
            numOfAdults: booking.numOfAdults,
            numOfChildren: booking.numOfChildren,
            linkedEventId: booking.linkedEventId || null
        };

        const fetchClientSecret = async () => {
            try {
                const response = await createCheckoutOnce(stay, (payload) => ApiService.createPaymentIntent(payload));

                if (cancelled) {
                    return;
                }

                if (response.statusCode !== 200 || !response.data?.clientSecret) {
                    throw new Error(response.message || 'Invalid response format from server');
                }

                setClientSecret(response.data.clientSecret);
                setPaymentIntentId(response.data.paymentIntentId);
                rememberPendingCheckout(response.data.bookingId);
                setBookingSummary((current) => ({
                    ...(current || booking),
                    totalPrice: response.data.totalPrice,
                    subtotal: response.data.subtotal,
                    discount: response.data.discount,
                    nights: response.data.nights,
                    bookingConfirmationCode: response.bookingConfirmationCode
                }));
            } catch (fetchError) {
                if (cancelled) {
                    return;
                }
                const backendMessage = fetchError.response?.data?.message || fetchError.message;
                setError(t(COPY.payment.initFailed) + ': ' + (backendMessage || ''));
            }
        };

        fetchClientSecret();
        return () => {
            cancelled = true;
        };
    }, [bookingData, t]);

    useEffect(() => {
        const untrack = trackPaymentPage();
        const onPageHide = () => {
            if (!confirmedRef.current) {
                releasePendingCheckout({ keepalive: true });
            }
        };
        window.addEventListener('pagehide', onPageHide);
        return () => {
            window.removeEventListener('pagehide', onPageHide);
            untrack();
            if (!confirmedRef.current) {
                scheduleReleaseIfPaymentPageClosed();
            }
        };
    }, []);

    const handleSubmit = async (event) => {
        event.preventDefault();
        setProcessing(true);
        setError(null);

        if (!stripe || !elements) {
            setError(t(COPY.payment.stripeOff));
            setProcessing(false);
            return;
        }

        if (!clientSecret) {
            setError(t(COPY.payment.expired));
            setProcessing(false);
            return;
        }

        try {
            const { error: stripeError, paymentIntent } = await stripe.confirmCardPayment(clientSecret, {
                payment_method: {
                    card: elements.getElement(CardElement),
                    billing_details: {
                        name: name,
                    },
                },
            });

            if (stripeError) {
                setError(stripeError.message || t(COPY.payment.payFailed));
                setProcessing(false);
                return;
            }

            if (paymentIntent.status === 'succeeded') {
                try {
                    const response = await ApiService.confirmBooking(paymentIntent.id || paymentIntentId);

                    if (response.statusCode === 200) {
                        confirmedRef.current = true;
                        clearPendingCheckout();
                        setConfirmedBooking({
                            ...bookingSummary,
                            paymentIntentId: paymentIntent.id,
                            bookingConfirmationCode: response.bookingConfirmationCode
                        });
                        setShowConfirmation(true);
                    } else {
                        throw new Error(response.message || 'Failed to confirm booking');
                    }
                } catch (confirmError) {
                    const backendMessage = confirmError.response?.data?.message || confirmError.message;
                    setError(
                        backendMessage
                            ? t(COPY.payment.confirmFailedDetail, backendMessage)
                            : t(COPY.payment.confirmFailed)
                    );
                    setProcessing(false);
                }
            }
        } catch (submitError) {
            setError(submitError.message || t(COPY.payment.tryAgain));
            setProcessing(false);
        }
    };

    const handleCancel = async () => {
        confirmedRef.current = true;
        await releasePendingCheckout();
        if (bookingSummary && bookingSummary.room) {
            navigate(`/room-details-book/${bookingSummary.room.id}`);
        } else {
            navigate('/rooms');
        }
    };

    if (showConfirmation) {
        return <BookingConfirmation bookingData={confirmedBooking} />;
    }

    const room = bookingSummary?.room;
    const roomTitle = room ? listingStayTitle(room, locale) : '';
    const roomPhoto = room?.roomPhotoUrl || (room?.images || []).find((image) => image?.url)?.url || null;
    const roomPlace = room ? [labelCity(room.city, locale), room.address].filter(Boolean).join(' · ') : '';

    return (
        <div className="payment-page">
            <CheckoutSteps current={1} />
            <div className="checkout-layout">
                <div className="payment-container">
                    <div className="payment-header">
                        <h2>{t(COPY.payment.title)}</h2>
                        <p className="payment-lead">{t(COPY.payment.lead, priceCaption)}</p>
                    </div>

                    <form onSubmit={handleSubmit} className="payment-form">
                        <div className="form-group">
                            <label htmlFor="name">{t(COPY.payment.fullName)}</label>
                            <input
                                type="text"
                                id="name"
                                value={name}
                                onChange={(e) => setName(e.target.value)}
                                placeholder={t(COPY.payment.fullNamePh)}
                                autoComplete="cc-name"
                                required
                            />
                        </div>

                        <div className="form-group">
                            <label>
                                {t(COPY.payment.card)}
                                <span className="card-brands" aria-hidden="true">
                                    <i className="fab fa-cc-visa"></i>
                                    <i className="fab fa-cc-mastercard"></i>
                                    <i className="fab fa-cc-amex"></i>
                                </span>
                            </label>
                            <div className="card-field">
                                <CardElement
                                    options={{
                                        style: {
                                            base: {
                                                fontSize: '16px',
                                                color: '#2b2118',
                                                fontFamily: 'Outfit, sans-serif',
                                                '::placeholder': {
                                                    color: '#7a6a5c',
                                                },
                                            },
                                            invalid: {
                                                color: '#b8432f',
                                            },
                                        },
                                        hidePostalCode: true
                                    }}
                                />
                            </div>
                            {STRIPE_TEST_MODE && <p className="test-card-hint">{t(CHECKOUT_COPY.testMode)}</p>}
                        </div>

                        {error && <div className="error-message">{error}</div>}

                        <div className="button-group">
                            <button
                                type="submit"
                                disabled={!stripe || !clientSecret || processing}
                                className={`pay-button ${processing ? 'processing' : ''}`}
                            >
                                {processing ? (
                                    <><span className="pay-spinner" aria-hidden="true"></span>{t(COPY.payment.processing)}</>
                                ) : (
                                    <><i className="fas fa-lock" aria-hidden="true"></i> {t(COPY.payment.pay, money(bookingSummary?.totalPrice))}</>
                                )}
                            </button>
                            <button
                                type="button"
                                onClick={handleCancel}
                                className="cancel-button"
                            >
                                {t(COPY.common.cancel)}
                            </button>
                        </div>

                        <ul className="payment-trust">
                            <li><i className="fas fa-shield-alt" aria-hidden="true"></i>{t(CHECKOUT_COPY.cardSafe)}</li>
                            <li><i className="fas fa-receipt" aria-hidden="true"></i>{t(CHECKOUT_COPY.noHiddenFees)}</li>
                        </ul>
                    </form>
                </div>

                {bookingSummary && (
                    <aside className="checkout-summary" aria-label={t(COPY.payment.summary)}>
                        {room && (
                            <div className="checkout-room">
                                {roomPhoto && <img src={roomPhoto} alt="" />}
                                <div>
                                    <span className="checkout-kicker">{t(CHECKOUT_COPY.yourStay)}</span>
                                    <h3>{roomTitle}</h3>
                                    {roomPlace && <p className="checkout-place">{roomPlace}</p>}
                                </div>
                            </div>
                        )}
                        <div className="checkout-dates">
                            <div>
                                <span>{t(COPY.search.checkIn)}</span>
                                <strong>{formatUiDate(bookingSummary.checkInDate, locale)}</strong>
                            </div>
                            <div>
                                <span>{t(COPY.search.checkOut)}</span>
                                <strong>{formatUiDate(bookingSummary.checkOutDate, locale)}</strong>
                            </div>
                        </div>
                        <div className="booking-summary">
                            <div className="summary-details">
                                <div className="summary-item">
                                    <span>{t(COPY.search.guests)}</span>
                                    <span>{t(COPY.payment.guestsLine, bookingSummary.totalNumOfGuest, bookingSummary.numOfAdults, bookingSummary.numOfChildren)}</span>
                                </div>
                                {bookingSummary.nights > 0 && (
                                    <div className="summary-item">
                                        <span>{t(CHECKOUT_COPY.nights, bookingSummary.nights)}</span>
                                        <span>{money(bookingSummary.subtotal ?? bookingSummary.totalPrice)}</span>
                                    </div>
                                )}
                                {bookingSummary.discount > 0 && (
                                    <>
                                        <div className="summary-item discount">
                                            <span>{t(COPY.payment.discount, DISCOUNT_PERCENT)}</span>
                                            <span>−{money(bookingSummary.discount)}</span>
                                        </div>
                                        <p className="discount-note">
                                            {t(COPY.payment.discountNote, DISCOUNT_PERCENT, GROUP_DISCOUNT_AFTER_GUESTS)}
                                        </p>
                                    </>
                                )}
                                <div className="summary-item total">
                                    <span>{t(COPY.payment.totalAmount)}</span>
                                    <span>{money(bookingSummary.totalPrice)}</span>
                                </div>
                            </div>
                        </div>
                        {room && <PriceTransparency room={room} checkIn={bookingSummary.checkInDate} />}
                    </aside>
                )}
            </div>
        </div>
    );
};

export default PaymentPage;
