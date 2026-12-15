import React, { useEffect, useState } from 'react';
import ApiService from '../../service/ApiService';
import { apartmentRoomsLabel } from '../../constants/apartmentRooms';
import { isHouseListing, listingProductLabel } from '../../constants/propertyKind';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import { useMoney } from '../../context/FxRatesContext';
import UserAvatar from '../common/UserAvatar';
import "../../styles/common.css";
import "../../styles/booking.css";
import StatusPill from '../common/StatusPill';

const FindBookingPage = () => {
    const { locale, t } = useUiLocale();
    const { formatMoneyPerNight } = useMoney();
    const [confirmationCode, setConfirmationCode] = useState('');
    const [bookingDetails, setBookingDetails] = useState(null);
    const [error, setError] = useState(null);
    const [success, setSuccess] = useState(null);
    const [isLoading, setIsLoading] = useState(false);
    const [currentUserId, setCurrentUserId] = useState(null);

    useEffect(() => {
        if (!ApiService.isAuthenticated()) {
            setCurrentUserId(null);
            return;
        }
        let cancelled = false;
        ApiService.getUserProfile()
            .then((response) => {
                if (!cancelled) {
                    setCurrentUserId(response.user?.id ?? null);
                }
            })
            .catch(() => {
                if (!cancelled) {
                    setCurrentUserId(null);
                }
            });
        return () => {
            cancelled = true;
        };
    }, []);

    const handleSearch = async () => {
        if (!confirmationCode.trim()) {
            setError(t(COPY.booking.enterCode));
            setTimeout(() => setError(''), 5000);
            return;
        }

        setIsLoading(true);
        setError(null);
        setBookingDetails(null);
        setSuccess(null);

        try {
            const response = await ApiService.getBookingByConfirmationCode(confirmationCode);
            setBookingDetails(response.booking);
        } catch (error) {
            setError(error.response?.data?.message || t(COPY.booking.searchError));
            setTimeout(() => setError(''), 5000);
        } finally {
            setIsLoading(false);
        }
    };

    const handleCancelBooking = async () => {
        if (!window.confirm(t(COPY.booking.cancelConfirm))) {
            return;
        }

        try {
            const response = await ApiService.cancelBooking(bookingDetails.id);
            if (response.statusCode === 200) {
                setSuccess(response.data?.refundId ? t(COPY.booking.cancelledRefund) : t(COPY.booking.cancelledOk));
                try {
                    const updated = await ApiService.getBookingByConfirmationCode(bookingDetails.bookingConfirmationCode);
                    setBookingDetails(updated.booking);
                } catch (refreshError) {
                    setBookingDetails({ ...bookingDetails, status: 'CANCELLED' });
                }
                setTimeout(() => setSuccess(''), 5000);
            }
        } catch (error) {
            setError(error.response?.data?.message || t(COPY.booking.cancelError));
            setTimeout(() => setError(''), 5000);
        }
    };

    const handleKeyPress = (e) => {
        if (e.key === 'Enter') {
            handleSearch();
        }
    };

    return (
        <div className="find-booking-page">
            <div className="find-booking-card">
                <header className="find-booking-header">
                    <h1>{t(COPY.booking.findTitle)}</h1>
                    <p>{t(COPY.booking.findLead)}</p>
                </header>
                <div className="search-container">
                    <label htmlFor="booking-confirmation-code">{t(COPY.booking.confirmation)}</label>
                    <div className="search-row">
                        <input
                            id="booking-confirmation-code"
                            required
                            type="text"
                            placeholder="e.g. CONF-12345"
                            value={confirmationCode}
                            onChange={(e) => setConfirmationCode(e.target.value)}
                            onKeyPress={handleKeyPress}
                            disabled={isLoading}
                        />
                        <button
                            type="button"
                            onClick={handleSearch}
                            disabled={isLoading}
                        >
                            {isLoading ? t(COPY.booking.searching) : t(COPY.booking.findAction)}
                        </button>
                    </div>
                </div>

                {error && <p className="error-message">{error}</p>}
                {success && <p className="success-message">{success}</p>}
            </div>

            {bookingDetails && (
                <div className="booking-details">
                    {bookingDetails.room?.roomPhotoUrl && (
                        <div className="booking-details-photo">
                            <img src={bookingDetails.room.roomPhotoUrl} alt={bookingDetails.room.hotelName || listingProductLabel(bookingDetails.room, locale)} />
                        </div>
                    )}
                    <div className="booking-details-body">
                        <h3>{t(COPY.booking.booking)}</h3>
                        <div className="detail-list">
                            <div className="detail-row">
                                <span>{t(COPY.common.code)}</span>
                                <span>{bookingDetails.bookingConfirmationCode}</span>
                            </div>
                            <div className="detail-row">
                                <span>{t(COPY.common.status)}</span>
                                <span><StatusPill status={bookingDetails.status} locale={locale} /></span>
                            </div>
                            <div className="detail-row">
                                <span>{t(COPY.search.checkIn)}</span>
                                <span>{bookingDetails.checkInDate}</span>
                            </div>
                            <div className="detail-row">
                                <span>{t(COPY.search.checkOut)}</span>
                                <span>{bookingDetails.checkOutDate}</span>
                            </div>
                            {bookingDetails.numOfAdults > 0 && (
                            <div className="detail-row">
                                <span>{t(COPY.search.adults)}</span>
                                <span>{bookingDetails.numOfAdults}</span>
                            </div>
                            )}
                            {bookingDetails.numOfChildren > 0 && (
                            <div className="detail-row">
                                <span>{t(COPY.search.children)}</span>
                                <span>{bookingDetails.numOfChildren}</span>
                            </div>
                            )}
                            {bookingDetails.totalNumOfGuest > 0 && (
                            <div className="detail-row">
                                <span>{t(COPY.booking.totalGuests)}</span>
                                <span>{bookingDetails.totalNumOfGuest}</span>
                            </div>
                            )}
                            {(bookingDetails.user?.email || bookingDetails.guestEmail) && (
                            <div className="detail-row">
                                <span>{t(COPY.common.email)}</span>
                                <span>{bookingDetails.user?.email || bookingDetails.guestEmail}</span>
                            </div>
                            )}
                            {bookingDetails.user && (
                                <div className="detail-row">
                                    <span>{t(COPY.common.guest)}</span>
                                    <span className="booking-guest">
                                        <UserAvatar user={bookingDetails.user} size={32} />
                                        {bookingDetails.user.firstName} {bookingDetails.user.lastName}
                                    </span>
                                </div>
                            )}
                        </div>

                        <h3>{t(COPY.booking.room)}</h3>
                        <div className="detail-list">
                            <div className="detail-row">
                                <span>{t(COPY.common.listing)}</span>
                                <span>
                                    {[
                                        bookingDetails.room.hotelName,
                                        listingProductLabel(bookingDetails.room, locale),
                                        !isHouseListing(bookingDetails.room) ? bookingDetails.room.roomType : null
                                    ].filter(Boolean).join(' · ')}
                                </span>
                            </div>
                            {apartmentRoomsLabel(bookingDetails.room.apartmentRooms, locale) && (
                                <div className="detail-row">
                                    <span>{t(COPY.booking.apartment)}</span>
                                    <span>{apartmentRoomsLabel(bookingDetails.room.apartmentRooms, locale)}</span>
                                </div>
                            )}
                            {bookingDetails.room.roomPrice != null && (
                            <div className="detail-row">
                                <span>{t(COPY.booking.priceNight)}</span>
                                <span>{formatMoneyPerNight(bookingDetails.room.roomPrice)}</span>
                            </div>
                            )}
                            {bookingDetails.room.roomDescription && (
                                <p className="booking-room-copy">{bookingDetails.room.roomDescription}</p>
                            )}
                        </div>

                        {bookingDetails.status !== 'CANCELLED'
                            && (ApiService.isAdmin()
                                || (currentUserId != null && bookingDetails.user?.id === currentUserId)) && (
                        <button
                            type="button"
                            className="cancel-booking"
                            onClick={handleCancelBooking}
                        >
                            {t(COPY.booking.cancelAction)}
                        </button>
                        )}
                    </div>
                </div>
            )}
        </div>
    );
};

export default FindBookingPage;
