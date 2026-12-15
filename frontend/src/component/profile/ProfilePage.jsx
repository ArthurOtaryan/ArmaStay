import React, { useState, useEffect, useRef } from 'react';
import { useNavigate } from 'react-router-dom';
import ApiService from '../../service/ApiService';
import { apartmentRoomsLabel } from '../../constants/apartmentRooms';
import { listingProductLabel, isHouseListing } from '../../constants/propertyKind';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import { useMoney } from '../../context/FxRatesContext';
import UserAvatar, { emitProfileUpdated } from '../common/UserAvatar';
import { incomingGuestName, incomingGuestPhone, incomingListingLabel } from '../../service/incomingBookings';
import ProtectionCases from './ProtectionCases';
import { releasePendingCheckout } from '../../service/checkoutHold';
import "../../styles/common.css";
import "../../styles/profile.css";
import { BlockBoundary } from '../common/BlockState';
import FavoritesSection from '../favorites/FavoritesSection';
import StatusPill from '../common/StatusPill';

const isAllowedProfilePhoto = (file) => {
    const type = (file.type || '').toLowerCase();
    const name = (file.name || '').toLowerCase();
    return /image\/(jpeg|jpg|pjpeg|png|webp)/.test(type)
        || /\.(jpe?g|png|webp)$/.test(name);
};

function LandlordIncomingSection({ bookings, locale, t, onCancel }) {
    const { formatMoney } = useMoney();
    return (
        <section className="bookings-section">
            <h2>{t(COPY.profile.incoming)}</h2>
            {bookings.length > 0 ? (
                <div className="booking-list">
                    {bookings.map((booking) => {
                        const guestPhone = incomingGuestPhone(booking.user);
                        return (
                            <article key={booking.id} className="booking-item">
                                {booking.room?.roomPhotoUrl && (
                                    <div className="booking-item-photo">
                                        <img
                                            src={booking.room.roomPhotoUrl}
                                            alt={incomingListingLabel(booking.room, locale)}
                                            className="room-photo"
                                        />
                                    </div>
                                )}
                                <div className="booking-item-body">
                                    <div className="detail-list">
                                        <div className="detail-row">
                                            <span>{t(COPY.common.guest)}</span>
                                            <span>{incomingGuestName(booking.user)}</span>
                                        </div>
                                        {booking.user?.email && (
                                            <div className="detail-row">
                                                <span>{t(COPY.common.email)}</span>
                                                <span>{booking.user.email}</span>
                                            </div>
                                        )}
                                        {guestPhone && (
                                            <div className="detail-row">
                                                <span>{t(COPY.common.phone)}</span>
                                                <span>{guestPhone}</span>
                                            </div>
                                        )}
                                        <div className="detail-row">
                                            <span>{t(COPY.common.code)}</span>
                                            <span>{booking.bookingConfirmationCode}</span>
                                        </div>
                                        <div className="detail-row">
                                            <span>{t(COPY.common.status)}</span>
                                            <span><StatusPill status={booking.status} locale={locale} /></span>
                                        </div>
                                        <div className="detail-row">
                                            <span>{t(COPY.search.checkIn)}</span>
                                            <span>{booking.checkInDate}</span>
                                        </div>
                                        <div className="detail-row">
                                            <span>{t(COPY.search.checkOut)}</span>
                                            <span>{booking.checkOutDate}</span>
                                        </div>
                                        <div className="detail-row">
                                            <span>{t(COPY.search.guests)}</span>
                                            <span>{booking.totalNumOfGuest}</span>
                                        </div>
                                        <div className="detail-row">
                                            <span>{t(COPY.common.listing)}</span>
                                            <span>{incomingListingLabel(booking.room, locale)}</span>
                                        </div>
                                        {booking.linkedEventId && (
                                            <p className="booking-event-mark">🔗 {t(COPY.protection.linked)}{booking.eventProtected ? ` · 🛡 ${t(COPY.protection.protectedMark)}` : ''}</p>
                                        )}
                                        {booking.totalPrice != null && (
                                            <div className="detail-row">
                                                <span>{t(COPY.common.total)}</span>
                                                <span>{formatMoney(booking.totalPrice)}</span>
                                            </div>
                                        )}
                                    </div>
                                    {booking.status === 'CONFIRMED' && (
                                        <button
                                            type="button"
                                            className="cancel-booking"
                                            onClick={() => onCancel(booking)}
                                        >
                                            {t(COPY.booking.cancelAction)}
                                        </button>
                                    )}
                                </div>
                            </article>
                        );
                    })}
                </div>
            ) : (
                <p className="profile-empty">{t(COPY.profile.noIncoming)}</p>
            )}
        </section>
    );
}

const ProfilePage = () => {
    const { locale, t } = useUiLocale();
    const [user, setUser] = useState(null);
    const [incomingBookings, setIncomingBookings] = useState([]);
    const [error, setError] = useState(null);
    const [success, setSuccess] = useState(null);
    const [uploadingPhoto, setUploadingPhoto] = useState(false);
    const [messagingRoomId, setMessagingRoomId] = useState(null);
    const photoInputRef = useRef(null);
    const navigate = useNavigate();

    useEffect(() => {
        const fetchUserProfile = async () => {
            try {
                const response = await ApiService.getUserProfile();
                const profile = response.user;
                const sessionRole = localStorage.getItem('role') || profile?.role;
                // Session role (JWT / localStorage), not the stored account role.
                // A Host signed in as Guest is still LANDLORD in the DB and would 403 on /landlord/**.
                if (ApiService.isLandlord()) {
                    setUser({ ...profile, role: sessionRole });
                    try {
                        const incoming = await ApiService.getLandlordIncomingBookings();
                        setIncomingBookings(incoming.bookingList || []);
                    } catch (incomingError) {
                        setIncomingBookings([]);
                        setError(incomingError.response?.data?.message || incomingError.message);
                    }
                    return;
                }
                const userPlusBookings = await ApiService.getUserBookings(profile.id);
                setUser({ ...userPlusBookings.user, role: sessionRole });
            } catch (error) {
                setError(error.response?.data?.message || error.message);
            }
        };

        fetchUserProfile();
    }, []);

    const handleLogout = async () => {
        await releasePendingCheckout();
        ApiService.logout();
        navigate('/home');
    };

    const handleEditProfile = () => {
        navigate('/edit-profile');
    };

    const handleCancelBooking = async (booking) => {
        if (!window.confirm(t(COPY.booking.cancelConfirm))) {
            return;
        }
        try {
            setError(null);
            setSuccess(null);
            const response = await ApiService.cancelBooking(booking.id);
            if (response.statusCode === 200) {
                setSuccess(response.data?.refundId ? t(COPY.booking.cancelledRefund) : t(COPY.booking.cancelledOk));
                setUser((prev) => ({
                    ...prev,
                    bookings: (prev?.bookings || []).map((item) => (
                        item.id === booking.id ? { ...item, status: 'CANCELLED' } : item
                    ))
                }));
            } else {
                setError(response.message || t(COPY.booking.cancelError));
            }
        } catch (err) {
            setError(err.response?.data?.message || t(COPY.booking.cancelError));
        }
    };

    const handleHostCancelBooking = async (booking) => {
        if (!window.confirm(t(COPY.booking.hostCancelConfirm))) {
            return;
        }
        try {
            setError(null);
            setSuccess(null);
            const response = await ApiService.cancelIncomingBooking(booking.id);
            if (response.statusCode === 200) {
                setSuccess(response.data?.refundId ? t(COPY.booking.cancelledRefund) : t(COPY.booking.cancelledOk));
                setIncomingBookings((prev) => prev.map((item) => (
                    item.id === booking.id ? { ...item, status: 'CANCELLED' } : item
                )));
            } else {
                setError(response.message || t(COPY.booking.cancelError));
            }
        } catch (err) {
            setError(err.response?.data?.message || t(COPY.booking.cancelError));
        }
    };

    const handleMessageHost = async (booking) => {
        const roomId = booking?.room?.id;
        if (!roomId || messagingRoomId) {
            return;
        }
        try {
            setError(null);
            setSuccess(null);
            setMessagingRoomId(roomId);
            const response = await ApiService.openHostThread(roomId);
            const threadId = response?.hostThread?.id;
            if (response?.statusCode === 200 && threadId) {
                navigate(`/messages?thread=${threadId}`);
                return;
            }
            setError(response?.message || t(COPY.messages.openFail));
        } catch (err) {
            setError(err.response?.data?.message || err.message || t(COPY.messages.openFail));
        } finally {
            setMessagingRoomId(null);
        }
    };

    const canMessageHost = (booking) => {
        const ownerId = booking?.room?.ownerId;
        const roomId = booking?.room?.id;
        if (!roomId || ownerId == null || user?.id == null) {
            return false;
        }
        return String(ownerId) !== String(user.id);
    };

    const handlePhotoChange = async (event) => {
        const file = event.target.files?.[0];
        event.target.value = '';
        if (!file) {
            return;
        }
        if (!isAllowedProfilePhoto(file)) {
            setError(t(COPY.profile.photoType));
            return;
        }
        try {
            setUploadingPhoto(true);
            setError(null);
            const response = await ApiService.uploadProfilePhoto(file);
            if (response.statusCode === 200 && response.user) {
                setUser((prev) => ({
                    ...prev,
                    ...response.user,
                    bookings: prev?.bookings,
                    role: prev?.role || response.user.role
                }));
                emitProfileUpdated(response.user);
            } else {
                setError(response.message || t(COPY.profile.photoFail));
            }
        } catch (err) {
            setError(err.response?.data?.message || err.message);
        } finally {
            setUploadingPhoto(false);
        }
    };

    return (
        <div className="profile-page">
            {error && <p className="error-message">{error}</p>}
            {success && <p className="success-message">{success}</p>}
            {!user && !error && <p className="profile-loading">{t(COPY.profile.loading)}</p>}
            {user && (
                <>
                    <header className="profile-header">
                        <div className="profile-identity">
                            <UserAvatar
                                user={user}
                                size={72}
                                uploading={uploadingPhoto}
                                onClick={() => photoInputRef.current?.click()}
                            />
                            <input
                                ref={photoInputRef}
                                type="file"
                                accept="image/jpeg,image/png,image/webp"
                                hidden
                                onChange={handlePhotoChange}
                            />
                            <div>
                                <h1>{t(COPY.profile.welcome, user.firstName)}</h1>
                                <p>{uploadingPhoto ? t(COPY.profile.uploading) : t(COPY.profile.photoHint)}</p>
                            </div>
                        </div>
                        <div className="profile-actions">
                            <button type="button" className="edit-profile-button" onClick={handleEditProfile}>
                                {t(COPY.profile.edit)}
                            </button>
                            <button type="button" className="logout-button" onClick={handleLogout}>
                                {t(COPY.nav.logout)}
                            </button>
                        </div>
                    </header>

                    <section className="profile-details">
                        <h2>{t(COPY.common.profile)}</h2>
                        <div className="detail-list">
                            <div className="detail-row">
                                <span>{t(COPY.common.email)}</span>
                                <span>{user.email}</span>
                            </div>
                            <div className="detail-row">
                                <span>{t(COPY.common.phone)}</span>
                                <span>{incomingGuestPhone(user)}</span>
                            </div>
                        </div>
                    </section>

                    <ProtectionCases host={ApiService.isLandlord()} />

                    {!ApiService.isLandlord() && !ApiService.isAdmin() && <BlockBoundary><FavoritesSection /></BlockBoundary>}

                    {ApiService.isLandlord() ? (
                        <LandlordIncomingSection
                            bookings={incomingBookings}
                            locale={locale}
                            t={t}
                            onCancel={handleHostCancelBooking}
                        />
                    ) : (
                        <section className="bookings-section">
                            <h2>{t(COPY.profile.history)}</h2>
                            {user.bookings && user.bookings.length > 0 ? (
                                <div className="booking-list">
                                    {user.bookings.map((booking) => (
                                        <article key={booking.id} className="booking-item">
                                            {booking.room?.roomPhotoUrl && (
                                                <div className="booking-item-photo">
                                                    <img
                                                        src={booking.room.roomPhotoUrl}
                                                        alt={booking.room.hotelName || listingProductLabel(booking.room, locale)}
                                                        className="room-photo"
                                                    />
                                                </div>
                                            )}
                                            <div className="booking-item-body">
                                                <div className="detail-list">
                                                    <div className="detail-row">
                                                        <span>{t(COPY.common.code)}</span>
                                                        <span>{booking.bookingConfirmationCode}</span>
                                                    </div>
                                                    <div className="detail-row">
                                                        <span>{t(COPY.common.status)}</span>
                                                        <span><StatusPill status={booking.status} locale={locale} /></span>
                                                    </div>
                                                    <div className="detail-row">
                                                        <span>{t(COPY.search.checkIn)}</span>
                                                        <span>{booking.checkInDate}</span>
                                                    </div>
                                                    <div className="detail-row">
                                                        <span>{t(COPY.search.checkOut)}</span>
                                                        <span>{booking.checkOutDate}</span>
                                                    </div>
                                                    <div className="detail-row">
                                                        <span>{t(COPY.search.guests)}</span>
                                                        <span>{booking.totalNumOfGuest}</span>
                                                    </div>
                                                    <div className="detail-row">
                                                        <span>{t(COPY.common.listing)}</span>
                                                        <span>
                                                            {[
                                                                booking.room.hotelName,
                                                                listingProductLabel(booking.room, locale),
                                                                !isHouseListing(booking.room) ? booking.room.roomType : null
                                                            ].filter(Boolean).join(' · ')}
                                                        </span>
                                                    </div>
                                                    {apartmentRoomsLabel(booking.room.apartmentRooms, locale) && (
                                                        <div className="detail-row">
                                                            <span>{t(COPY.booking.apartment)}</span>
                                                            <span>{apartmentRoomsLabel(booking.room.apartmentRooms, locale)}</span>
                                                        </div>
                                                    )}
                                                </div>
                                                {booking.linkedEventId && (
                                                    <p className="booking-event-mark">🔗 {t(COPY.protection.linked)}{booking.eventProtected ? ` · 🛡 ${t(COPY.protection.protectedMark)}` : ''}</p>
                                                )}
                                                {canMessageHost(booking) && (
                                                    <button
                                                        type="button"
                                                        className="message-host"
                                                        onClick={() => handleMessageHost(booking)}
                                                        disabled={messagingRoomId === booking.room.id}
                                                    >
                                                        {t(COPY.messages.writeHost)}
                                                    </button>
                                                )}
                                                {booking.status !== 'CANCELLED' && (
                                                    <button
                                                        type="button"
                                                        className="cancel-booking"
                                                        onClick={() => handleCancelBooking(booking)}
                                                    >
                                                        {t(COPY.booking.cancelAction)}
                                                    </button>
                                                )}
                                            </div>
                                        </article>
                                    ))}
                                </div>
                            ) : (
                                <p className="profile-empty">{t(COPY.profile.noBookings)}</p>
                            )}
                        </section>
                    )}
                </>
            )}
        </div>
    );
};

export default ProfilePage;
