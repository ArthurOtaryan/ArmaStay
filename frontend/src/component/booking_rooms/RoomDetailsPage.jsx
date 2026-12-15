import React, { useState, useEffect, useMemo, useRef } from 'react';
import { useParams, useNavigate, useSearchParams } from 'react-router-dom';
import ApiService from '../../service/ApiService';
import DatePicker from 'react-datepicker';
import ReviewSection from '../common/ReviewSection';
import Map from '../Map';
import { apartmentRoomsLabel } from '../../constants/apartmentRooms';
import { isHouseListing, listingProductLabel, listingStayTitle, roomTypeLabel } from '../../constants/propertyKind';
import { stayTagCaption } from '../../constants/stayGeo';
import { labelCity, labelMarz } from '../../constants/geoLabels';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import { useMoney } from '../../context/FxRatesContext';
import { GROUP_DISCOUNT_AFTER_GUESTS, GROUP_DISCOUNT_RATE, quoteStay } from '../../service/stayPrice';
import {
    occupyingIsoNights,
    excludeDatesForCheckIn,
    excludeDatesForCheckOut,
    localDateToIso,
    selectedRangeHitsOccupied
} from '../../service/guestCalendar';
import MonthRentCalendar from './MonthRentCalendar';
import EventPriceReasons, { eventExtra, eventTitles } from './EventPriceReasons';
import useStickyCardHeight from './useStickyCardHeight';
import StayDemandNotice, { isoDay } from './StayDemandNotice';
import PriceFairnessBlock from './PriceFairnessBlock';
import EventLinkChoice from './EventLinkChoice';
import ReviewSummaryBlock from './ReviewSummaryBlock';
import { BlockBoundary } from '../common/BlockState';
import HonestyBlock from './HonestyBlock';
import AmenitiesSection from './AmenitiesSection';
import RoomPhotoMosaic from './RoomPhotoMosaic';
import FavoriteButton from '../favorites/FavoriteButton';
import PriceTransparency from './PriceTransparency';
import SimilarStays from './SimilarStays';
import ShareButton from './ShareButton';
import { ROOM_PAGE_COPY } from '../../constants/roomPageCopy';
import 'leaflet/dist/leaflet.css';
import 'react-datepicker/dist/react-datepicker.css';
import '../../styles/RoomDetailsPage.css';

const galleryUrls = (room) => {
  const images = [...(room.images || [])]
    .filter((image) => image?.url)
    .sort((a, b) => {
      if (a.isPrimary && !b.isPrimary) return -1;
      if (!a.isPrimary && b.isPrimary) return 1;
      return (a.displayOrder ?? 0) - (b.displayOrder ?? 0);
    });
  const urls = images.map((image) => image.url);
  if (urls.length > 0) {
    return urls;
  }
  return room.roomPhotoUrl ? [room.roomPhotoUrl] : [];
};

const formatClock = (value) => {
  if (!value) {
    return null;
  }
  const text = String(value);
  return text.length >= 5 ? text.slice(0, 5) : text;
};

const RoomDetailsPage = () => {
  const navigate = useNavigate();
  const { locale, t } = useUiLocale();
  const { formatMoney, formatMoneyPerNight } = useMoney();
  const { roomId } = useParams();
  // ?event=ID from an event search or the chat: the booking is linked to that event unless the guest unticks it.
  const [searchParams] = useSearchParams();
  const preferredEventId = searchParams.get('event');
  const [linkedEventId, setLinkedEventId] = useState(null);
  const [roomDetails, setRoomDetails] = useState(null);
  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState(null);
  const [checkInDate, setCheckInDate] = useState(null);
  const [checkOutDate, setCheckOutDate] = useState(null);
  const [numAdults, setNumAdults] = useState(1);
  const [numChildren, setNumChildren] = useState(0);
  const [userId, setUserId] = useState('');
  const [errorMessage, setErrorMessage] = useState('');
  const [hostChatError, setHostChatError] = useState('');
  const [openingHostChat, setOpeningHostChat] = useState(false);
  const [rentByMonth, setRentByMonth] = useState(false);
  const [nightPrices, setNightPrices] = useState(null);
  const [priceReasons, setPriceReasons] = useState([]);
  const bookingSectionRef = useRef(null);
  const priceDetailsRef = useRef(null);
  useStickyCardHeight(bookingSectionRef, Boolean(roomDetails));
  const occupiedIso = useMemo(
    () => occupyingIsoNights(roomDetails?.bookings, roomDetails?.stayBlocks),
    [roomDetails]
  );
  const occupiedSet = useMemo(() => new Set(occupiedIso), [occupiedIso]);
  const checkInExcludeDates = useMemo(
    () => excludeDatesForCheckIn(roomDetails?.bookings, roomDetails?.stayBlocks),
    [roomDetails]
  );
  const checkOutExcludeDates = useMemo(
    () => excludeDatesForCheckOut(roomDetails?.bookings, roomDetails?.stayBlocks),
    [roomDetails]
  );
  const liveGuests = (Number.isFinite(numAdults) ? numAdults : 0) + (Number.isFinite(numChildren) ? numChildren : 0);
  useEffect(() => {
    setNightPrices(null);
    setPriceReasons([]);
    if (!roomId || !checkInDate || !checkOutDate || checkOutDate.getTime() <= checkInDate.getTime()) {
      return undefined;
    }
    let cancelled = false;
    // The same per-night prices the booking and Stripe use (event prices the host accepted included).
    ApiService.getNightlyPrices(roomId, isoDay(checkInDate), isoDay(checkOutDate))
      .then((response) => {
        if (!cancelled) {
          setNightPrices(response?.data?.nights || null);
          setPriceReasons(response?.data?.reasons || []);
        }
      })
      .catch(() => {
        if (!cancelled) {
          setNightPrices(null);
        }
      });
    return () => {
      cancelled = true;
    };
  }, [roomId, checkInDate, checkOutDate]);

  const liveQuote = useMemo(() => {
    if (!roomDetails || !checkInDate || !checkOutDate) {
      return null;
    }
    if (checkOutDate.getTime() <= checkInDate.getTime()) {
      return null;
    }
    return quoteStay({
      nightlyPrice: roomDetails.roomPrice,
      startDate: checkInDate,
      endDate: checkOutDate,
      totalGuests: liveGuests,
      nightlyPrices: nightPrices ? nightPrices.map((night) => night.price) : undefined
    });
  }, [roomDetails, checkInDate, checkOutDate, liveGuests, nightPrices]);
  const eventNights = (nightPrices || []).filter((night) => night.adjusted).length;

  useEffect(() => {
    const fetchData = async () => {
      try {
        setIsLoading(true);
        
        // Anyone can look at a listing; signing in is needed only to book, review or message the host.
        const response = await ApiService.getRoomById(roomId);
        setRoomDetails(response.room);

        if (ApiService.isAuthenticated()) {
          try {
            const userProfile = await ApiService.getUserProfile();
            setUserId(userProfile.user.id);
          } catch (profileError) {
            setUserId('');
          }
        }
      } catch (error) {
        console.error('Error fetching room details:', error);
        console.error('Error response:', error.response);
        console.error('Error status:', error.response?.status);
        console.error('Error data:', error.response?.data);
        
        if (error.response?.status === 403) {
          setError('Access denied. Your session may have expired. Please log out and log in again.');
        } else {
          setError(error.response?.data?.message || 'Failed to load room details. Please try again.');
        }
      } finally {
        setIsLoading(false);
      }
    };
    fetchData();
  }, [roomId]);

  const canMessageHost = Boolean(
    roomDetails
    && userId
    && !ApiService.isLandlord()
    && roomDetails.ownerId
    && String(roomDetails.ownerId) !== String(userId)
  );

  const openHostChat = async () => {
    if (!ApiService.isAuthenticated()) {
      navigate('/login', { state: { from: { pathname: `/room-details-book/${roomId}` } } });
      return;
    }
    setHostChatError('');
    setOpeningHostChat(true);
    try {
      const response = await ApiService.openHostThread(roomId);
      const threadId = response?.hostThread?.id;
      if (!threadId) {
        setHostChatError(response?.message || t(COPY.messages.writeHost));
        return;
      }
      navigate(`/messages?thread=${threadId}`);
    } catch (error) {
      setHostChatError(error.response?.data?.message || error.message);
    } finally {
      setOpeningHostChat(false);
    }
  };

  useEffect(() => {
    setRentByMonth(false);
    setCheckInDate(null);
    setCheckOutDate(null);
  }, [roomId]);

  const switchRentMode = (monthly) => {
    setRentByMonth(monthly);
    setCheckInDate(null);
    setCheckOutDate(null);
    setErrorMessage('');
  };

  const onMonthStay = (stay) => {
    setCheckInDate(stay.checkIn);
    setCheckOutDate(stay.checkOut);
    setErrorMessage('');
  };

  const handleConfirmBooking = async () => {
    if (!ApiService.isAuthenticated()) {
      navigate('/login', { state: { from: { pathname: `/room-details-book/${roomId}` } } });
      return;
    }

    if (!checkInDate || !checkOutDate) {
      setErrorMessage('Please select check-in and check-out dates.');
      setTimeout(() => setErrorMessage(''), 5000);
      return;
    }

    if (selectedRangeHitsOccupied(checkInDate, checkOutDate, occupiedSet)) {
      setErrorMessage('Some of the selected dates are already booked. Please choose another range.');
      setTimeout(() => setErrorMessage(''), 5000);
      return;
    }

    if (isNaN(numAdults) || numAdults < 1 || isNaN(numChildren) || numChildren < 0) {
      setErrorMessage('Please enter a valid number of guests.');
      setTimeout(() => setErrorMessage(''), 5000);
      return;
    }

    if (numAdults > roomDetails.maxAdults) {
      setErrorMessage(`Maximum number of adults exceeded. Maximum allowed: ${roomDetails.maxAdults}`);
      setTimeout(() => setErrorMessage(''), 5000);
      return;
    }

    if (numChildren > roomDetails.maxChildren) {
      setErrorMessage(`Maximum number of children exceeded. Maximum allowed: ${roomDetails.maxChildren}`);
      setTimeout(() => setErrorMessage(''), 5000);
      return;
    }

    const startDate = checkInDate;
    const endDate = checkOutDate;
    const totalGuests = liveGuests;
    const quote = quoteStay({
      nightlyPrice: roomDetails.roomPrice,
      startDate,
      endDate,
      totalGuests
    });

    if (isHouseListing(roomDetails) && Number(roomDetails.minNights) > 0 && quote.nights < Number(roomDetails.minNights)) {
      setErrorMessage(`This house requires at least ${roomDetails.minNights} nights.`);
      setTimeout(() => setErrorMessage(''), 5000);
      return;
    }

    // Format dates as yyyy-mm-dd in local time
    const formatLocalDate = (dateObj) => {
      const year = dateObj.getFullYear();
      const month = String(dateObj.getMonth() + 1).padStart(2, '0');
      const day = String(dateObj.getDate()).padStart(2, '0');
      return `${year}-${month}-${day}`;
    };

    // Prepare booking data
    const bookingData = {
      checkInDate: formatLocalDate(startDate),
      checkOutDate: formatLocalDate(endDate),
      numOfAdults: numAdults,
      numOfChildren: numChildren,
      totalNumOfGuest: totalGuests,
      nights: quote.nights,
      subtotal: quote.subtotal,
      discount: quote.discount,
      totalPrice: quote.total,
      room: roomDetails,
      user: { id: userId },
      linkedEventId
    };

    navigate('/payment', {
      state: { bookingData }
    });
  };

  if (isLoading) {
    return <p className='room-detail-loading'>{t(COPY.booking.loadingRoom)}</p>;
  }

  if (error) {
    return <p className='room-detail-loading'>{error}</p>;
  }

  if (!roomDetails) {
    return <p className='room-detail-loading'>{t(COPY.booking.notFound)}</p>;
  }

  const { roomType, bookings } = roomDetails;
  const photos = galleryUrls(roomDetails);
  const roomsLabel = apartmentRoomsLabel(roomDetails.apartmentRooms, locale);
  const guestTotal = (roomDetails.maxAdults || 0) + (roomDetails.maxChildren || 0);
  const title = listingStayTitle(roomDetails, locale);
  const place = [labelCity(roomDetails.city, locale),
    roomDetails.marz && labelMarz(roomDetails.marz, locale) !== labelCity(roomDetails.city, locale) ? labelMarz(roomDetails.marz, locale) : null]
    .filter(Boolean).join(', ');
  const rating = Number(roomDetails.avgRating) > 0 ? Number(roomDetails.avgRating) : null;
  const policy = COPY.policy[String(roomDetails.cancellationPolicy || '').toUpperCase()];
  const facts = [
    { icon: isHouseListing(roomDetails) ? 'fa-home' : 'fa-hotel', label: listingProductLabel(roomDetails, locale),
      value: !isHouseListing(roomDetails) && roomDetails.roomType ? roomTypeLabel(roomDetails.roomType, locale) : roomsLabel },
    { icon: 'fa-user-friends', label: t(COPY.search.guestCount, guestTotal),
      value: `${t(COPY.search.adults)} ${roomDetails.maxAdults || 0} · ${t(COPY.search.children)} ${roomDetails.maxChildren || 0}` },
    roomDetails.minNights > 0 ? { icon: 'fa-moon', label: t(COPY.booking.minStay, roomDetails.minNights), value: null } : null,
    roomDetails.eventProtection ? { icon: 'fa-shield-alt', label: t(COPY.eventProtection.badge), value: t(COPY.eventProtection.badgeHint), accent: true } : null
  ].filter(Boolean);
  const rules = isHouseListing(roomDetails) ? [
    formatClock(roomDetails.checkInTime) && { icon: 'fa-sign-in-alt', text: t(COPY.booking.checkInFrom, formatClock(roomDetails.checkInTime)) },
    formatClock(roomDetails.checkOutTime) && { icon: 'fa-sign-out-alt', text: t(COPY.booking.checkOutBy, formatClock(roomDetails.checkOutTime)) },
    roomDetails.minNights > 0 && { icon: 'fa-moon', text: t(COPY.booking.minStay, roomDetails.minNights) },
    policy && { icon: 'fa-undo-alt', text: `${t(COPY.booking.cancellation)}: ${t(policy)}` },
    Number(roomDetails.securityDeposit) > 0 && { icon: 'fa-lock', text: t(COPY.booking.deposit, formatMoney(roomDetails.securityDeposit)) }
  ].filter(Boolean) : [];

  const discountPercent = Math.round(GROUP_DISCOUNT_RATE * 100);
  const priceBlock = (
    <div className="booking-price">
      <span className="booking-price-amount">
        {formatMoney(liveQuote ? liveQuote.total : roomDetails.roomPrice)}
      </span>
      <span className="booking-price-unit">
        {liveQuote ? t(COPY.booking.totalPrice) : t(COPY.common.perNight)}
      </span>
      {rating && (
        <span className="booking-price-rating">
          <i className="fas fa-star" aria-hidden="true"></i> {rating.toFixed(1)}
          {roomDetails.reviewCount > 0 && <span> · {t(COPY.booking.reviewsCount, roomDetails.reviewCount)}</span>}
        </span>
      )}
    </div>
  );

  const renderDayContents = (day, date) => {
    const isBooked = occupiedSet.has(localDateToIso(date));
    return (
      <div className={`day-content ${isBooked ? 'booked' : ''}`}>
        {day}
      </div>
    );
  };

  return (
    <div className="room-details-booking rd">
      <header className="rd-head">
        <div className="rd-title-row">
          <h1>{title}</h1>
          <div className="rd-title-actions">
            <ShareButton title={title} />
            <FavoriteButton room={roomDetails} variant="page" />
          </div>
        </div>
        <div className="rd-subline">
          {rating && (
            <span className="rd-rating">
              <i className="fas fa-star" aria-hidden="true"></i> {rating.toFixed(1)}
              {roomDetails.reviewCount > 0 && <span className="rd-muted"> · {t(COPY.booking.reviewsCount, roomDetails.reviewCount)}</span>}
            </span>
          )}
          {place && <span><i className="fas fa-map-marker-alt" aria-hidden="true"></i> {place}</span>}
          {roomDetails.address && roomDetails.address !== place && <span className="rd-muted">{roomDetails.address}</span>}
          {roomDetails.guestChecked && (
            <span className="rd-head-badge" title={t(COPY.search.checkedBadgeHint)}>✔ {t(COPY.search.checkedBadge)}</span>
          )}
          {roomDetails.eventProtection && (
            <span className="rd-head-badge" title={t(COPY.eventProtection.badgeHint)}>🛡 {t(COPY.eventProtection.badge)}</span>
          )}
        </div>
      </header>

      <RoomPhotoMosaic key={roomId} photos={photos} title={title} />

      <div className="room-details-layout">
        <div className="room-details-main">
          <ul className="rd-facts">
            {facts.map((fact) => (
              <li key={fact.label} className={fact.accent ? 'rd-fact rd-fact-accent' : 'rd-fact'} title={fact.accent ? fact.value : undefined}>
                <i className={`fas ${fact.icon}`} aria-hidden="true"></i>
                <span>
                  <strong>{fact.label}</strong>
                  {fact.value && !fact.accent && <small>{fact.value}</small>}
                </span>
              </li>
            ))}
          </ul>

          {(roomDetails.stayTags || []).length > 0 && (
            <div className="rd-tags">
              {roomDetails.stayTags.map((tag) => (
                <span key={tag} className="room-chip">{stayTagCaption(tag, locale)}</span>
              ))}
            </div>
          )}

          {roomDetails.roomDescription && (
            <section className="rd-section">
              <h2>{t(COPY.booking.about)}</h2>
              <p className="description">{roomDetails.roomDescription}</p>
            </section>
          )}

          <BlockBoundary resetKey={`amenities-${roomId}`}><AmenitiesSection amenities={roomDetails.amenities} /></BlockBoundary>

          {!isHouseListing(roomDetails) && Array.isArray(roomDetails.siblingRooms) && roomDetails.siblingRooms.length > 0 && (
            <section className="rd-section sibling-rooms">
              <h2>{t(COPY.booking.others)}</h2>
              <ul className="sibling-rooms-list">
                {roomDetails.siblingRooms.map((sibling) => (
                  <li key={sibling.id}>
                    <button
                      type="button"
                      className="sibling-room-link"
                      onClick={() => navigate(`/room-details-book/${sibling.id}`)}
                    >
                      <span>{listingStayTitle(sibling, locale)}</span>
                      <strong>{formatMoneyPerNight(sibling.roomPrice)}</strong>
                    </button>
                  </li>
                ))}
              </ul>
            </section>
          )}

          {rules.length > 0 && (
            <section className="rd-section">
              <h2>{t(COPY.booking.rules)}</h2>
              <ul className="rd-rules">
                {rules.map((rule) => (
                  <li key={rule.text}>
                    <i className={`fas ${rule.icon}`} aria-hidden="true"></i>
                    <span>{rule.text}</span>
                  </li>
                ))}
              </ul>
            </section>
          )}

          {roomDetails.latitude && roomDetails.longitude && (
            <section className="rd-section room-location">
              <h2>{t(COPY.booking.location)}</h2>
              {place && <p className="rd-muted rd-location-line">{[...new Set([place, roomDetails.address])].filter(Boolean).join(' · ')}</p>}
              <div className="map-wrapper">
                <Map
                  position={[parseFloat(roomDetails.latitude), parseFloat(roomDetails.longitude)]}
                  zoom={15}
                  title={roomDetails.address || roomType}
                />
              </div>
            </section>
          )}

          <section className="rd-section rd-reviews">
            <BlockBoundary resetKey={`summary-${roomId}`}><ReviewSummaryBlock roomId={roomId} /></BlockBoundary>
            <BlockBoundary resetKey={`honesty-${roomId}`}><HonestyBlock roomId={roomId} /></BlockBoundary>
            <BlockBoundary resetKey={`reviews-${roomId}`}>
              <ReviewSection roomId={roomId} userId={userId} bookings={bookings} />
            </BlockBoundary>
          </section>

          {bookings && bookings.length > 0 && (
            <section className="rd-section existing-bookings">
              <h2>{t(COPY.booking.existing)}</h2>
              <ul className="booking-list">
                {bookings.map((booking, index) => (
                  <li key={`${booking.checkInDate}-${index}`} className="booking-item">
                    <span className="booking-number">{t(COPY.booking.bookingN, index + 1)}</span>
                    <span className="booking-text">{t(COPY.search.checkIn)}: {booking.checkInDate}</span>
                    <span className="booking-text">{t(COPY.search.checkOut)}: {booking.checkOutDate}</span>
                  </li>
                ))}
              </ul>
            </section>
          )}
        </div>

        {ApiService.isLandlord() ? (
          <aside className="booking-section" ref={bookingSectionRef}>
            {priceBlock}
            <p className="booking-host-note">{t(COPY.booking.hostCannot)}</p>
          </aside>
        ) : (
        <aside className="booking-section" ref={bookingSectionRef}>
          {priceBlock}
          {rentByMonth && <h3>{t(COPY.booking.months)}</h3>}
          {isHouseListing(roomDetails) && (
            <button
              type="button"
              className="month-rent-toggle"
              aria-pressed={rentByMonth}
              onClick={() => switchRentMode(!rentByMonth)}
            >
              {rentByMonth ? t(COPY.booking.rentByNight) : t(COPY.booking.rentByMonth)}
            </button>
          )}
          <p className="booking-date-hint">
            {rentByMonth ? t(COPY.booking.monthHint) : t(COPY.search.unavailableDates)}
          </p>
          {rentByMonth ? (
            <MonthRentCalendar occupiedIso={occupiedIso} onChange={onMonthStay} />
          ) : (
          <div className="date-picker-container">
            <div className="guest-div">
              <label htmlFor="room-check-in">{t(COPY.search.checkIn)}</label>
              <DatePicker
                id="room-check-in"
                selected={checkInDate}
                onChange={(date) => setCheckInDate(date)}
                selectsStart
                startDate={checkInDate}
                endDate={checkOutDate}
                minDate={new Date()}
                placeholderText={t(COPY.search.checkIn)}
                className="date-picker-input"
                renderDayContents={renderDayContents}
                excludeDates={checkInExcludeDates}
              />
            </div>
            <div className="guest-div">
              <label htmlFor="room-check-out">{t(COPY.search.checkOut)}</label>
              <DatePicker
                id="room-check-out"
                selected={checkOutDate}
                onChange={(date) => setCheckOutDate(date)}
                selectsEnd
                startDate={checkInDate}
                endDate={checkOutDate}
                minDate={checkInDate || new Date()}
                placeholderText={t(COPY.search.checkOut)}
                className="date-picker-input"
                renderDayContents={renderDayContents}
                excludeDates={checkOutExcludeDates}
              />
            </div>
          </div>
          )}

          <div className="guest-container">
            <div className="guest-div">
              <label htmlFor="room-adults">{t(COPY.booking.adultsMax, roomDetails.maxAdults)}</label>
              <input
                id="room-adults"
                type="number"
                min="1"
                max={roomDetails.maxAdults}
                value={numAdults}
                onChange={(e) => setNumAdults(parseInt(e.target.value))}
              />
            </div>
            <div className="guest-div">
              <label htmlFor="room-children">{t(COPY.booking.childrenMax, roomDetails.maxChildren)}</label>
              <input
                id="room-children"
                type="number"
                min="0"
                max={roomDetails.maxChildren}
                value={numChildren}
                onChange={(e) => setNumChildren(parseInt(e.target.value))}
              />
            </div>
          </div>

          {errorMessage && (
            <div className="error-message">
              {errorMessage}
            </div>
          )}

          <EventLinkChoice
            roomId={roomId}
            checkInDate={checkInDate}
            checkOutDate={checkOutDate}
            preferredEventId={preferredEventId}
            value={linkedEventId}
            onChange={setLinkedEventId}
          />

          <div className="booking-confirmation">
            {liveQuote ? (
              <div className="booking-summary">
                <p>
                  <span>{t(COPY.booking.nightsCount, liveQuote.nights)}</span>
                  <span>{formatMoney(liveQuote.subtotal)}</span>
                </p>
                {priceReasons.length > 0 ? (
                  <p className="booking-summary-event">
                    <span>
                      {eventTitles(priceReasons) || t(COPY.demand.eventPrice)}{' '}
                      <button
                        type="button"
                        onClick={() => priceDetailsRef.current?.scrollIntoView({ behavior: 'smooth', block: 'start' })}
                      >
                        {t(COPY.demand.details)}
                      </button>
                    </span>
                    <span>{t(COPY.demand.includes, formatMoney(eventExtra(priceReasons)))}</span>
                  </p>
                ) : eventNights > 0 && (
                  <p className="booking-summary-note">{t(COPY.demand.eventPricedNights, eventNights)}</p>
                )}
                <p>
                  <span>{t(COPY.search.guests)}</span>
                  <span>{liveGuests}</span>
                </p>
                {liveQuote.discount > 0 && (
                  <>
                    <p className="booking-summary-discount">
                      <span>{t(COPY.payment.discount, discountPercent)}</span>
                      <span>−{formatMoney(liveQuote.discount)}</span>
                    </p>
                    <p className="booking-summary-note">
                      {t(COPY.payment.discountNote, discountPercent, GROUP_DISCOUNT_AFTER_GUESTS)}
                    </p>
                  </>
                )}
                <p className="booking-summary-total">
                  <span>{t(COPY.payment.totalAmount)}</span>
                  <span>{formatMoney(liveQuote.total)}</span>
                </p>
                <PriceTransparency room={roomDetails} checkIn={checkInDate} />
              </div>
            ) : (
              <p className="booking-total-hint">{t(COPY.booking.selectDatesTotal)}</p>
            )}
            <button className="book-now-button" onClick={handleConfirmBooking}>
              {t(COPY.booking.calculate)}
            </button>
            {canMessageHost && (
              <>
                <button
                  type="button"
                  className="message-host-button"
                  onClick={openHostChat}
                  disabled={openingHostChat}
                >
                  {t(COPY.messages.writeHost)}
                </button>
                {hostChatError && <p className="error-message">{hostChatError}</p>}
              </>
            )}
            <p className="booking-secure-note">
              <i className="fas fa-lock" aria-hidden="true"></i> {t(ROOM_PAGE_COPY.securePay)}
            </p>
          </div>
        </aside>
        )}

        {/* After the card, so on a phone it follows the dates; on a wide screen the grid puts it beside the card. */}
        {!ApiService.isLandlord() && (
        <div className="rd-price-details" ref={priceDetailsRef}>
          <BlockBoundary resetKey={`demand-${roomId}`}>
            <StayDemandNotice roomId={roomId} checkInDate={checkInDate} checkOutDate={checkOutDate} />
            <EventPriceReasons reasons={priceReasons} />
          </BlockBoundary>

          <BlockBoundary resetKey={`price-${roomId}`}>
          <PriceFairnessBlock
            roomId={roomId}
            checkInDate={checkInDate}
            checkOutDate={checkOutDate}
            adults={numAdults}
            onPickDates={(start, end) => {
              setCheckInDate(start);
              setCheckOutDate(end);
            }}
          />
          </BlockBoundary>
        </div>
        )}
      </div>

      <BlockBoundary resetKey={`similar-${roomId}`}><SimilarStays roomId={roomId} city={roomDetails.city} /></BlockBoundary>

      {!ApiService.isLandlord() && (
        <div className="booking-sticky-cta">
          <div className="booking-sticky-price">
            <strong>
              {formatMoney(liveQuote ? liveQuote.total : roomDetails.roomPrice)}
            </strong>
            <span>{liveQuote ? t(COPY.booking.totalPrice) : t(COPY.common.perNight)}</span>
          </div>
          <button
            type="button"
            className="book-now-button"
            onClick={() => bookingSectionRef.current?.scrollIntoView({ behavior: 'smooth', block: 'start' })}
          >
            {t(COPY.booking.calculate)}
          </button>
        </div>
      )}
    </div>
  );
};

export default RoomDetailsPage;
