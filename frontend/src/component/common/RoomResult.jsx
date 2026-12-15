import React, { useEffect, useState } from 'react';
import { useNavigate, Link } from 'react-router-dom';
import ApiService from '../../service/ApiService';
import { apartmentRoomsLabel } from '../../constants/apartmentRooms';
import { isHouseListing, listingProductLabel, listingStayTitle, roomTypeLabel } from '../../constants/propertyKind';
import { stayGeoLine } from '../../constants/stayGeo';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import { useMoney } from '../../context/FxRatesContext';
import { monthlyFromNightly } from '../../service/stayPrice';
import { FairnessIcon, fairnessLabel } from '../booking_rooms/PriceFairnessBlock';
import FavoriteButton from '../favorites/FavoriteButton';
import CompareButton from '../compare/CompareButton';
import './RoomResult.css';

/**
 * stay: { checkIn, checkOut, adults } when the search has dates; then each card gets a price traffic-light mark
 * from one batch request (nothing is shown without dates or when the check has too little data).
 */
const RoomResult = ({ room, roomSearchResults = [], priceByMonth = false, stay = null }) => {
    const navigate = useNavigate();
    const { t, locale } = useUiLocale();
    const [lights, setLights] = useState({});
    const roomIds = (room ? [room] : roomSearchResults).map((item) => item.id).filter(Boolean).slice(0, 30);
    const idsKey = roomIds.join(',');

    useEffect(() => {
        setLights({});
        if (!stay?.checkIn || !stay?.checkOut || !idsKey) {
            return undefined;
        }
        let cancelled = false;
        Promise.resolve(ApiService.getPriceFairnessBatch(stay.checkIn, stay.checkOut, stay.adults || 1, idsKey.split(',').map(Number)))
            .then((response) => {
                if (!cancelled) {
                    const byId = {};
                    (response?.data || []).forEach((light) => {
                        byId[light.roomId] = light;
                    });
                    setLights(byId);
                }
            })
            .catch(() => {
                if (!cancelled) {
                    setLights({});
                }
            });
        return () => {
            cancelled = true;
        };
    }, [stay?.checkIn, stay?.checkOut, stay?.adults, idsKey]);

    const renderFairness = (roomItem) => {
        const light = lights[roomItem.id];
        if (!light || !light.enoughData || !light.color) {
            return null;
        }
        const label = fairnessLabel(light.color, light.deviationPct, 0, t);
        return (
            <span className={`price-fairness-dot price-fairness-dot-${light.color.toLowerCase()}`} title={label} aria-label={label} role="img">
                <FairnessIcon color={light.color} />
                {light.color !== 'GREEN' && <span className="price-fairness-dot-text">+{light.deviationPct}%</span>}
            </span>
        );
    };
    const { formatMoneyPerNight, formatMoneyPerMonth } = useMoney();
    const isAdmin = ApiService.isAdmin();
    const isLandlord = ApiService.isLandlord();

    const renderRating = (roomItem) => {
        const rating = roomItem.avgRating;
        if (roomItem.reviewCount === 0) {
            // Never the town's average as this listing's own rating.
            return (
                <p className="new-listing">
                    <span className="new-listing-badge">{t(COPY.search.newBadge)}</span>
                    <span>{roomItem.townRating > 0 ? t(COPY.search.townAverage, Number(roomItem.townRating).toFixed(1)) : t(COPY.search.noReviewsYet)}</span>
                </p>
            );
        }
        // A rated listing shows its score on the photo (renderPhotoRating).
        return null;
    };

    const renderPhotoRating = (roomItem) => {
        const rating = Number(roomItem.avgRating);
        if (!roomItem.reviewCount || !(rating > 0)) {
            return null;
        }
        return (
            <span className="room-photo-rating" title={`${rating.toFixed(1)} / 5`}>
                <span aria-hidden="true">★</span> {rating.toFixed(1)}
                <span className="room-photo-rating-count">({roomItem.reviewCount})</span>
            </span>
        );
    };

    const renderRoomItem = (roomItem) => {
        const roomsLabel = apartmentRoomsLabel(roomItem.apartmentRooms, locale);
        const geoLine = stayGeoLine(roomItem, locale);
        const showMonth = priceByMonth && isHouseListing(roomItem);
        const priceLine = showMonth
            ? formatMoneyPerMonth(monthlyFromNightly(roomItem.roomPrice))
            : formatMoneyPerNight(roomItem.roomPrice);
        return (
            <div key={roomItem.id} className="room-list-item">
                {/* Next to the photo, not inside it: a tap on the heart must not open the card. */}
                <FavoriteButton room={roomItem} />
                <div
                    className="room-image-container"
                    onClick={isAdmin || isLandlord ? undefined : () => navigate(`/room-details-book/${roomItem.id}`)}
                >
                    {renderPhotoRating(roomItem)}
                    {(roomItem.guestChecked || roomItem.eventProtection) && (
                        <span className="room-photo-badges">
                            {roomItem.guestChecked && (
                                <span className="guest-checked-badge" title={t(COPY.search.checkedBadgeHint)}>✔ {t(COPY.search.checkedBadge)}</span>
                            )}
                            {roomItem.eventProtection && (
                                <span className="event-protection-badge" title={t(COPY.eventProtection.badgeHint)}>🛡 {t(COPY.eventProtection.badge)}</span>
                            )}
                        </span>
                    )}
                    <img 
                        className='room-list-item-image' 
                        src={roomItem.roomPhotoUrl} 
                        alt={listingStayTitle(roomItem, locale)}
                        onError={(e) => {
                            e.target.onerror = null;
                            e.target.src = 'https://via.placeholder.com/400x300?text=Room+Image';
                        }}
                    />
                </div>
                <div className="room-details">
                    <div className="room-header">
                        <h3 className="room-type">
                            {isAdmin || isLandlord ? listingStayTitle(roomItem, locale) : (
                                <Link to={`/room-details-book/${roomItem.id}`} className="room-title-link">{listingStayTitle(roomItem, locale)}</Link>
                            )}
                        </h3>
                        <div className="hotel-name-container">
                            <i className={`fas ${isHouseListing(roomItem) ? 'fa-home' : 'fa-hotel'}`}></i>
                            <span className="hotel-name">{listingProductLabel(roomItem, locale)}</span>
                            {!isHouseListing(roomItem) && roomItem.roomType && (
                                <span className="home-label"> · {roomTypeLabel(roomItem.roomType, locale)}</span>
                            )}
                        </div>
                    </div>
                    <p className="room-description">{roomItem.roomDescription}</p>
                    {isHouseListing(roomItem) && roomsLabel && (
                        <p className="listing-meta">{roomsLabel}</p>
                    )}
                    {geoLine && (
                        <p className="listing-meta stay-geo">{geoLine}</p>
                    )}
                    <div className="room-capacity">
                        <div className="capacity-item">
                            <i className="fas fa-male"></i>
                            <span>{t(COPY.search.upToAdults, roomItem.maxAdults)}</span>
                        </div>
                        <div className="capacity-item">
                            <i className="fas fa-child"></i>
                            <span>{t(COPY.search.upToChildren, roomItem.maxChildren)}</span>
                        </div>
                    </div>
                    {renderRating(roomItem)}
                    <div className="room-price-row">
                        <p className="room-price-line">{priceLine} {renderFairness(roomItem)}</p>
                        <CompareButton room={roomItem} />
                    </div>
                    <div className='book-now-div'>
                        {isAdmin ? (
                            <>
                                <button
                                    className="edit-room-button"
                                    onClick={() => navigate(`/admin/edit-room/${roomItem.id}`)}
                                >
                                <i className="fas fa-edit"></i> {t(COPY.booking.editRoom)}
                                </button>
                                <button
                                    type="button"
                                    className="occupancy-room-button"
                                    onClick={() => navigate(`/admin/rooms/${roomItem.id}/calendar`)}
                                >
                                    {t(COPY.landlord.occupancy)}
                                </button>
                            </>
                        ) : isLandlord ? (
                            <p className="listing-meta">{t(COPY.booking.hostCannotShort)}</p>
                        ) : (
                            <button
                                className="book-now-button"
                                onClick={() => navigate(`/room-details-book/${roomItem.id}`)}
                            >
                                <i className="fas fa-calendar-check"></i> {t(COPY.booking.viewBook)}
                            </button>
                        )}
                    </div>
                </div>
            </div>
        );
    };

    return (
        <section className="room-results">
            {room ? (
                renderRoomItem(room)
            ) : (
                roomSearchResults.map(roomItem => renderRoomItem(roomItem))
            )}
        </section>
    );
};

export default RoomResult;
