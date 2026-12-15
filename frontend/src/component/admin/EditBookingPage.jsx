import React, { useState, useEffect } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import ApiService from '../../service/ApiService';
import { apartmentRoomsLabel } from '../../constants/apartmentRooms';
import { isHouseListing, listingProductLabel } from '../../constants/propertyKind';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import { useMoney } from '../../context/FxRatesContext';
import { formatPersonName } from '../../service/userName';
import { incomingGuestPhone } from '../../service/incomingBookings';
import UserAvatar from '../common/UserAvatar';
import '../../styles/booking.css';
import StatusPill from '../common/StatusPill';

const EditBookingPage = () => {
    const navigate = useNavigate();
    const { bookingCode } = useParams();
    const { locale, t } = useUiLocale();
    const { formatMoneyPerNight } = useMoney();
    const [bookingDetails, setBookingDetails] = useState(null);
    const [error, setError] = useState(null);
    const [success, setSuccessMessage] = useState(null);

    useEffect(() => {
        const fetchBookingDetails = async () => {
            try {
                const response = await ApiService.getBookingByConfirmationCode(bookingCode);
                setBookingDetails(response.booking);
            } catch (fetchError) {
                setError(fetchError.message);
            }
        };

        fetchBookingDetails();
    }, [bookingCode]);

    const cancelBooking = async (bookingId) => {
        if (!window.confirm(t(COPY.booking.cancelConfirm))) {
            return;
        }

        try {
            const response = await ApiService.cancelBooking(bookingId);
            if (response.statusCode === 200) {
                setSuccessMessage(t(COPY.booking.cancelledOk));
                setTimeout(() => {
                    setSuccessMessage('');
                    navigate('/admin/manage-bookings');
                }, 3000);
            }
        } catch (cancelError) {
            setError(cancelError.response?.data?.message || cancelError.message);
            setTimeout(() => setError(''), 5000);
        }
    };

    const room = bookingDetails?.room;
    const guestName = formatPersonName(bookingDetails?.user);
    const phone = incomingGuestPhone(bookingDetails?.user);
    const listingName = room
        ? [
            room.hotelName,
            listingProductLabel(room, locale),
            !isHouseListing(room) ? room.roomType : null
        ].filter(Boolean).join(' · ')
        : '';

    return (
        <div className="find-booking-page">
            <header className="find-booking-header">
                <h1>{t(COPY.listing.bookingDetail)}</h1>
                {bookingCode && <p>{bookingCode}</p>}
            </header>
            {error && <p className="error-message">{error}</p>}
            {success && <p className="success-message">{success}</p>}
            {bookingDetails && (
                <div className="booking-details">
                    {room?.roomPhotoUrl && (
                        <div className="booking-details-photo">
                            <img src={room.roomPhotoUrl} alt={listingName} />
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
                        </div>

                        <h3>{t(COPY.listing.booker)}</h3>
                        <div className="detail-list">
                            {guestName && (
                                <div className="detail-row">
                                    <span>{t(COPY.common.guest)}</span>
                                    <span className="booking-guest">
                                        <UserAvatar user={bookingDetails.user} size={32} />
                                        {guestName}
                                    </span>
                                </div>
                            )}
                            {(bookingDetails.user?.email || bookingDetails.guestEmail) && (
                                <div className="detail-row">
                                    <span>{t(COPY.common.email)}</span>
                                    <span>{bookingDetails.user?.email || bookingDetails.guestEmail}</span>
                                </div>
                            )}
                            {phone && (
                                <div className="detail-row">
                                    <span>{t(COPY.common.phone)}</span>
                                    <span>{phone}</span>
                                </div>
                            )}
                        </div>

                        {room && (
                            <>
                                <h3>{t(COPY.booking.room)}</h3>
                                <div className="detail-list">
                                    <div className="detail-row">
                                        <span>{t(COPY.common.listing)}</span>
                                        <span>{listingName}</span>
                                    </div>
                                    {apartmentRoomsLabel(room.apartmentRooms, locale) && (
                                        <div className="detail-row">
                                            <span>{t(COPY.booking.apartment)}</span>
                                            <span>{apartmentRoomsLabel(room.apartmentRooms, locale)}</span>
                                        </div>
                                    )}
                                    {room.roomPrice != null && (
                                        <div className="detail-row">
                                            <span>{t(COPY.booking.priceNight)}</span>
                                            <span>{formatMoneyPerNight(room.roomPrice)}</span>
                                        </div>
                                    )}
                                    {room.roomDescription && (
                                        <p className="booking-room-copy">{room.roomDescription}</p>
                                    )}
                                </div>
                            </>
                        )}

                        {bookingDetails.status !== 'CANCELLED' && (
                            <button
                                type="button"
                                className="cancel-booking"
                                onClick={() => cancelBooking(bookingDetails.id)}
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

export default EditBookingPage;
