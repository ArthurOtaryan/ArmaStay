import React, { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import ApiService from '../../service/ApiService';
import { apartmentRoomsLabel } from '../../constants/apartmentRooms';
import { isHouseListing, listingProductLabel } from '../../constants/propertyKind';
import { COPY } from '../../constants/uiCopy';
import { labelCity } from '../../constants/geoLabels';
import { DATE_LOCALES } from '../../constants/uiLocale';
import { useUiLocale } from '../../context/UiLocaleContext';
import { useMoney } from '../../context/FxRatesContext';
import StatusNotice from '../common/StatusNotice';
import '../../styles/landlord.css';
import HonestyListingButton from './HonestyListingButton';
import { HOST_REPLY_COPY } from '../../constants/hostReplyCopy';

function formatArrival(value, locale) {
    if (!value) {
        return '';
    }
    const date = new Date(`${value}T00:00:00`);
    if (Number.isNaN(date.getTime())) {
        return value;
    }
    return date.toLocaleDateString(DATE_LOCALES[locale] || DATE_LOCALES.en, {
        day: 'numeric',
        month: 'short'
    });
}

const LandlordListingsPage = () => {
    const { t, locale } = useUiLocale();
    const { formatMoneyPerNight } = useMoney();
    const navigate = useNavigate();
    const [rooms, setRooms] = useState([]);
    const [error, setError] = useState('');
    const [loading, setLoading] = useState(true);

    const loadRooms = useCallback(async () => {
        try {
            setLoading(true);
            setError('');
            const response = await ApiService.getLandlordRooms();
            setRooms(response.roomList || []);
        } catch (err) {
            setRooms([]);
            setError(ApiService.apiErrorMessage(err, t(COPY.landlord.error)));
        } finally {
            setLoading(false);
        }
    }, [t]);

    useEffect(() => {
        loadRooms();
    }, [loadRooms]);

    const handleDelete = async (roomId) => {
        if (!window.confirm(t(COPY.listing.deleteAsk))) {
            return;
        }
        try {
            const response = await ApiService.deleteLandlordRoom(roomId);
            if (response.statusCode === 200) {
                setRooms((prev) => prev.filter((room) => room.id !== roomId));
            } else {
                setError(response.message || 'Could not delete listing');
            }
        } catch (err) {
            setError(err.response?.data?.message || err.message);
        }
    };

    return (
        <div className="landlord-page">
            <header className="landlord-header">
                <div>
                    <h1>{t(COPY.landlord.title)}</h1>
                    <p className="landlord-subtitle">
                        {t(COPY.landlord.subtitle)}
                    </p>
                </div>
                <div className="landlord-header-actions">
                    <button type="button" className="ghost-btn" onClick={() => navigate('/profile')}>
                        {t(COPY.landlord.incoming)}
                    </button>
                    <button type="button" className="ghost-btn" onClick={() => navigate('/landlord/reviews')}>
                        ★ {t(HOST_REPLY_COPY.open)}
                    </button>
                    <button type="button" className="landlord-primary-btn" onClick={() => navigate('/landlord/listings/new')}>
                        {t(COPY.landlord.add)}
                    </button>
                </div>
            </header>
            <div className="landlord-toolbar">
                <span>{t(COPY.landlord.count, rooms.length)}</span>
            </div>
            {error && !loading && rooms.length > 0 && <p className="error-message">{error}</p>}
            {loading && <StatusNotice kind="loading" title={t(COPY.landlord.loading)} />}
            {!loading && error && rooms.length === 0 && (
                <StatusNotice
                    kind="error"
                    title={error}
                    actionLabel={t(COPY.landlord.retry)}
                    onAction={loadRooms}
                />
            )}
            {!loading && !error && rooms.length === 0 && (
                <StatusNotice
                    kind="empty"
                    title={t(COPY.landlord.empty)}
                    actionLabel={t(COPY.landlord.emptyAction)}
                    onAction={() => navigate('/landlord/listings/new')}
                />
            )}
            <div className="listing-grid">
                {rooms.map((room) => (
                    <article key={room.id} className="listing-card">
                        <div className="listing-card-photo">
                            <img
                                src={room.roomPhotoUrl}
                                alt={room.hotelName || listingProductLabel(room, locale)}
                                onError={(e) => {
                                    e.target.onerror = null;
                                    e.target.src = 'https://via.placeholder.com/400x300?text=Listing';
                                }}
                            />
                        </div>
                        <div className="listing-card-body">
                            <span className={`status-badge status-${room.moderationStatus}`}>
                                {t(COPY.status[room.moderationStatus]) || room.moderationStatus}
                            </span>
                            <h3>{room.hotelName || listingProductLabel(room, locale)}</h3>
                            <p className="listing-meta">
                                {[
                                    labelCity(room.city, locale),
                                    listingProductLabel(room, locale),
                                    isHouseListing(room)
                                        ? apartmentRoomsLabel(room.apartmentRooms, locale)
                                        : room.roomType,
                                    formatMoneyPerNight(room.roomPrice)
                                ].filter(Boolean).join(' · ')}
                            </p>
                            {room.moderationStatus === 'REJECTED' && room.moderationNote && (
                                <p className="listing-moderation-note">
                                    {t(COPY.landlord.rejectedNote)}: {room.moderationNote}
                                </p>
                            )}
                            {room.unreadMessages != null && (
                                <p className="listing-card-facts">
                                    <span>
                                        {room.nextCheckIn
                                            ? t(COPY.landlord.nextCheckIn, formatArrival(room.nextCheckIn, locale))
                                            : t(COPY.landlord.noCheckIn)}
                                    </span>
                                    <span>{t(COPY.landlord.unread, room.unreadMessages)}</span>
                                </p>
                            )}
                            <div className="listing-card-actions">
                                <button type="button" className="ghost-btn" onClick={() => navigate(`/landlord/listings/${room.id}`)}>
                                    {t(COPY.landlord.edit)}
                                </button>
                                <button type="button" className="ghost-btn" onClick={() => navigate(`/landlord/listings/${room.id}/calendar`)}>
                                    {t(COPY.landlord.calendar)}
                                </button>
                                <button type="button" className="ghost-btn" onClick={() => navigate(`/landlord/listings/${room.id}/prices`)}>
                                    {t(COPY.prices.button)}
                                </button>
                                <HonestyListingButton roomId={room.id} />
                                <button type="button" className="listing-delete" onClick={() => handleDelete(room.id)}>
                                    {t(COPY.landlord.delete)}
                                </button>
                            </div>
                        </div>
                    </article>
                ))}
            </div>
        </div>
    );
};

export default LandlordListingsPage;
