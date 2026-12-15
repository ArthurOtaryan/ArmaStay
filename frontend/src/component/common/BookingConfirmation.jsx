import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import '../../styles/common.css';
import '../../styles/BookingConfirmation.css';
import { COPY } from '../../constants/uiCopy';
import { CHECKOUT_COPY } from '../../constants/checkoutCopy';
import { formatUiDate } from '../../constants/uiLocale';
import { listingStayTitle } from '../../constants/propertyKind';
import { labelCity } from '../../constants/geoLabels';
import { useUiLocale } from '../../context/UiLocaleContext';
import { useMoney } from '../../context/FxRatesContext';
import { downloadStayCalendar } from '../../service/calendarFile';
import CheckoutSteps from '../payment/CheckoutSteps';

/** After a paid booking. It stays on screen (no automatic jump away), so the guest can keep the booking number. */
const BookingConfirmation = ({ bookingData }) => {
    const { t, locale } = useUiLocale();
    const { formatMoney: money } = useMoney();
    const [copied, setCopied] = useState(false);
    const code = bookingData?.bookingConfirmationCode;
    const room = bookingData?.room;
    const title = room ? listingStayTitle(room, locale) : '';
    const place = room ? [labelCity(room.city, locale), room.address].filter(Boolean).join(', ') : '';

    useEffect(() => {
        if (!copied) {
            return undefined;
        }
        const timer = setTimeout(() => setCopied(false), 2000);
        return () => clearTimeout(timer);
    }, [copied]);

    const copyCode = async () => {
        try {
            await navigator.clipboard.writeText(code);
            setCopied(true);
        } catch (ignored) {
            /* clipboard not allowed: the number is still on screen */
        }
    };

    const addToCalendar = () => downloadStayCalendar({
        code,
        title,
        place,
        checkIn: bookingData?.checkInDate,
        checkOut: bookingData?.checkOutDate,
        url: room?.id ? `${window.location.origin}/room-details-book/${room.id}` : window.location.origin
    });

    return (
        <div className="confirmation-container">
            <CheckoutSteps current={2} />
            <div className="confirmation-content">
                <div className="checkmark-container">
                    <svg className="checkmark" xmlns="http://www.w3.org/2000/svg" viewBox="0 0 52 52">
                        <circle className="checkmark__circle" cx="26" cy="26" r="25" fill="none"/>
                        <path className="checkmark__check" fill="none" d="M14.1 27.2l7.1 7.2 16.7-16.8"/>
                    </svg>
                </div>
                <h2>{t(COPY.payment.confirmed)}</h2>
                <p className="confirmation-message">
                    {t(COPY.payment.thanks)}
                </p>

                {code && (
                    <div className="confirmation-code">
                        <span className="confirmation-code-label">{t(COPY.payment.reference)}</span>
                        <div className="confirmation-code-row">
                            <strong>{code}</strong>
                            <button type="button" className="confirmation-copy" onClick={copyCode}>
                                <i className={`fas ${copied ? 'fa-check' : 'fa-copy'}`} aria-hidden="true"></i>
                                {copied ? t(CHECKOUT_COPY.copied) : t(CHECKOUT_COPY.copy)}
                            </button>
                        </div>
                        <p>{t(CHECKOUT_COPY.keepCode)}</p>
                    </div>
                )}

                <div className="confirmation-ticket">
                    {room?.roomPhotoUrl && <img src={room.roomPhotoUrl} alt="" />}
                    <div className="confirmation-ticket-body">
                        {title && <h3>{title}</h3>}
                        {place && <p className="confirmation-place">{place}</p>}
                        <ul className="confirmation-list">
                            <li>
                                <strong>{t(COPY.search.checkIn)}</strong>
                                <span className="confirmation-value">{formatUiDate(bookingData?.checkInDate, locale)}</span>
                            </li>
                            <li>
                                <strong>{t(COPY.search.checkOut)}</strong>
                                <span className="confirmation-value">{formatUiDate(bookingData?.checkOutDate, locale)}</span>
                            </li>
                            <li>
                                <strong>{t(COPY.common.total)}</strong>
                                <span className="confirmation-value">{money(bookingData?.totalPrice)}</span>
                            </li>
                        </ul>
                    </div>
                </div>

                <div className="confirmation-actions">
                    <Link to="/profile" className="confirmation-primary">{t(CHECKOUT_COPY.myTrips)}</Link>
                    <button type="button" className="confirmation-secondary" onClick={addToCalendar}>
                        <i className="far fa-calendar-plus" aria-hidden="true"></i> {t(CHECKOUT_COPY.addCalendar)}
                    </button>
                    <Link to="/home" className="confirmation-link">{t(CHECKOUT_COPY.home)}</Link>
                </div>
            </div>
        </div>
    );
};

export default BookingConfirmation;
