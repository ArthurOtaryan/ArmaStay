import React, { useState, useEffect, useMemo } from 'react';
import { useSearchParams } from 'react-router-dom';
import ApiService from '../../service/ApiService';
import "../../styles/common.css";
import "../../styles/rooms.css";
import Pagination from '../common/Pagination';
import RoomResult from '../common/RoomResult';
import DualLabel from '../common/DualLabel';
import KindChips from '../common/KindChips';
import RoomCardSkeleton from '../common/RoomCardSkeleton';
import StatusNotice from '../common/StatusNotice';
import { APARTMENT_ROOM_OPTIONS } from '../../constants/apartmentRooms';
import { COPY, HOUSING_CHIP_OPTIONS } from '../../constants/uiCopy';
import { roomTypeLabel } from '../../constants/propertyKind';
import { useUiLocale } from '../../context/UiLocaleContext';
import { useMoney } from '../../context/FxRatesContext';
import { labeledCities, labeledMarzes } from '../../constants/geoLabels';
import { citiesInMarz, MARZ_OPTIONS, STAY_TAG_OPTIONS } from '../../constants/stayGeo';
import {
    accommodationToPropertyKind,
    buildRoomSearchQuery,
    ROOM_SORTS,
    propertyKindToAccommodation
} from '../../service/roomSearchQuery';
import { MONTH_NIGHTS, scaleDisplayedPrice } from '../../service/stayPrice';
import AmenityFilterChips from './AmenityFilterChips';

const isHouseRoomType = (type) => String(type || '').toLowerCase() === 'house';
const todayIso = () => new Date().toISOString().split('T')[0];

const AllRoomsPage = () => {
  const { t, locale } = useUiLocale();
  const { priceCaption, currency, toUsd } = useMoney();
  const [searchParams, setSearchParams] = useSearchParams();
  const [rooms, setRooms] = useState([]);
  const [totalCount, setTotalCount] = useState(0);
  const [roomTypes, setRoomTypes] = useState([]);
  const [selectedRoomType, setSelectedRoomType] = useState('');
  const [minPrice, setMinPrice] = useState('');
  const [maxPrice, setMaxPrice] = useState('');
  const [currentPage, setCurrentPage] = useState(1);
  const [roomsPerPage] = useState(15);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [reloadToken, setReloadToken] = useState(0);
  const [numAdults, setNumAdults] = useState(searchParams.get('guests') || '');
  const [numChildren, setNumChildren] = useState('');
  const [minRating, setMinRating] = useState(0);
  const [onlyProtected, setOnlyProtected] = useState(searchParams.get('eventProtection') === 'true');
  const [amenityFilter, setAmenityFilter] = useState(searchParams.get('amenities') || '');
  const [selectedCity, setSelectedCity] = useState(searchParams.get('city') || '');
  const [availableCities, setAvailableCities] = useState([]);
  const [geoCatalog, setGeoCatalog] = useState([]);
  const [accommodationType, setAccommodationType] = useState(
    propertyKindToAccommodation(searchParams.get('propertyKind'))
  );
  const [selectedApartmentRooms, setSelectedApartmentRooms] = useState(
    searchParams.get('apartmentRooms') || ''
  );
  const [checkIn, setCheckIn] = useState(searchParams.get('checkIn') || '');
  const [checkOut, setCheckOut] = useState(searchParams.get('checkOut') || '');
  const [selectedMarz, setSelectedMarz] = useState(searchParams.get('marz') || '');
  const [selectedStayTag, setSelectedStayTag] = useState(searchParams.get('stayTag') || '');
  const [sort, setSort] = useState(ROOM_SORTS[searchParams.get('sort')] ? searchParams.get('sort') : '');
  const [filtersOpen, setFiltersOpen] = useState(false);
  const [showMonthly, setShowMonthly] = useState(false);

  useEffect(() => {
    const loadLookups = async () => {
      try {
        const [cities, types] = await Promise.all([
          ApiService.getCities(),
          ApiService.getRoomTypes()
        ]);
        setAvailableCities(Array.isArray(cities) ? cities : []);
        setRoomTypes(Array.isArray(types) ? types : []);
      } catch (loadError) {
        console.error('Error fetching search lookups:', loadError.message);
      }
      try {
        const catalog = await ApiService.getGeoCatalog();
        setGeoCatalog(Array.isArray(catalog) ? catalog : []);
      } catch (loadError) {
        console.error('Error fetching geo catalog:', loadError.message);
      }
    };

    loadLookups();
  }, []);

  const applyHousingType = (value) => {
    setAccommodationType(value);
    if (value === 'homes' || (value === 'hotels' && isHouseRoomType(selectedRoomType))) {
      setSelectedRoomType('');
    }
    if (value !== 'homes' && showMonthly) {
      setMinPrice((current) => scaleDisplayedPrice(current, 1 / MONTH_NIGHTS));
      setMaxPrice((current) => scaleDisplayedPrice(current, 1 / MONTH_NIGHTS));
      setShowMonthly(false);
    }
  };

  const setPriceByMonth = (next) => {
    if (next === showMonthly || accommodationType !== 'homes') {
      return;
    }
    const factor = next ? MONTH_NIGHTS : 1 / MONTH_NIGHTS;
    setMinPrice((current) => scaleDisplayedPrice(current, factor));
    setMaxPrice((current) => scaleDisplayedPrice(current, factor));
    setShowMonthly(next);
  };

  useEffect(() => {
    const propertyKind = accommodationToPropertyKind(accommodationType);
    const nextParams = new URLSearchParams();
    if (selectedCity) nextParams.set('city', selectedCity);
    if (checkIn && checkOut) {
      nextParams.set('checkIn', checkIn);
      nextParams.set('checkOut', checkOut);
    }
    if (numAdults !== '') nextParams.set('guests', String(numAdults));
    if (propertyKind) nextParams.set('propertyKind', propertyKind);
    if (selectedApartmentRooms) nextParams.set('apartmentRooms', String(selectedApartmentRooms));
    if (selectedMarz) nextParams.set('marz', selectedMarz);
    if (selectedStayTag) nextParams.set('stayTag', selectedStayTag);
    if (onlyProtected) nextParams.set('eventProtection', 'true');
    if (amenityFilter) nextParams.set('amenities', amenityFilter);
    if (sort) nextParams.set('sort', sort);
    setSearchParams(nextParams, { replace: true });
  }, [
    accommodationType,
    selectedCity,
    selectedApartmentRooms,
    selectedRoomType,
    numAdults,
    checkIn,
    checkOut,
    selectedMarz,
    selectedStayTag,
    onlyProtected,
    amenityFilter,
    sort,
    setSearchParams
  ]);

  useEffect(() => {
    setCurrentPage(1);
  }, [
    accommodationType,
    selectedCity,
    selectedApartmentRooms,
    selectedRoomType,
    minPrice,
    maxPrice,
    minRating,
    numAdults,
    numChildren,
    checkIn,
    checkOut,
    selectedMarz,
    selectedStayTag,
    onlyProtected,
    amenityFilter,
    sort
  ]);

  useEffect(() => {
    const propertyKind = accommodationToPropertyKind(accommodationType);
    const nightlyUsdBound = (raw) => {
      if (raw === '') {
        return '';
      }
      const usd = toUsd(raw);
      if (!Number.isFinite(usd)) {
        return '';
      }
      return showMonthly ? usd / MONTH_NIGHTS : usd;
    };
    let cancelled = false;
    const fetchRooms = async () => {
      try {
        setLoading(true);
        setError(null);
        const query = buildRoomSearchQuery({
          city: selectedCity,
          checkIn,
          checkOut,
          guests: numAdults,
          propertyKind,
          apartmentRooms: selectedApartmentRooms,
          roomType: accommodationType === 'homes' ? '' : selectedRoomType,
          minPrice: nightlyUsdBound(minPrice),
          maxPrice: nightlyUsdBound(maxPrice),
          minChildren: numChildren,
          minRating,
          limit: roomsPerPage,
          page: Math.max(0, currentPage - 1),
          marz: selectedMarz,
          stayTag: selectedStayTag,
          eventProtection: onlyProtected,
          amenities: amenityFilter,
          ...ROOM_SORTS[sort]
        });
        const response = await ApiService.searchRooms(query);
        if (cancelled) {
          return;
        }
        if (response.statusCode === 200) {
          setRooms(response.roomList || []);
          setTotalCount(Number(response.totalCount ?? (response.roomList || []).length));
        } else {
          setRooms([]);
          setError(response.message || t(COPY.search.error));
        }
      } catch (fetchError) {
        if (!cancelled) {
          console.error('Error fetching rooms:', fetchError.message);
          setRooms([]);
          setError(fetchError.response?.data?.message || t(COPY.search.error));
        }
      } finally {
        if (!cancelled) {
          setLoading(false);
        }
      }
    };

    fetchRooms();
    return () => {
      cancelled = true;
    };
  }, [
    accommodationType,
    selectedCity,
    selectedApartmentRooms,
    selectedRoomType,
    maxPrice,
    minRating,
    numAdults,
    checkIn,
    checkOut,
    minPrice,
    numChildren,
    currentPage,
    roomsPerPage,
    reloadToken,
    selectedMarz,
    selectedStayTag,
    onlyProtected,
    amenityFilter,
    sort,
    showMonthly,
    toUsd,
    t
  ]);

  const displayedRooms = rooms;

  const parseGuestValue = (raw) => (raw === '' ? '' : parseInt(raw, 10));

  const clearFilters = () => {
    setSelectedRoomType('');
    setMinPrice('');
    setMaxPrice('');
    setNumAdults('');
    setNumChildren('');
    setMinRating(0);
    setSelectedCity('');
    setAccommodationType('all');
    setSelectedApartmentRooms('');
    setSelectedMarz('');
    setSelectedStayTag('');
    setOnlyProtected(false);
    setAmenityFilter('');
    setCheckIn('');
    setCheckOut('');
    setShowMonthly(false);
    setCurrentPage(1);
  };

  const currentRooms = displayedRooms;

  const paginate = (pageNumber) => setCurrentPage(pageNumber);

  const foundCount = totalCount;
  const foundLabel = t(COPY.search.found, foundCount);
  const citiesForMarz = useMemo(
    () => citiesInMarz(availableCities, geoCatalog, selectedMarz),
    [availableCities, geoCatalog, selectedMarz]
  );
  const cityOptions = useMemo(
    () => labeledCities(citiesForMarz, locale),
    [citiesForMarz, locale]
  );

  useEffect(() => {
    if (!selectedCity || !selectedMarz || geoCatalog.length === 0) {
      return;
    }
    const stillInMarz = citiesInMarz([selectedCity], geoCatalog, selectedMarz).length > 0;
    if (!stillInMarz) {
      setSelectedCity('');
    }
  }, [geoCatalog, selectedCity, selectedMarz]);
  const marzOptions = useMemo(
    () => labeledMarzes(MARZ_OPTIONS, locale),
    [locale]
  );

  const renderResults = () => {
    if (loading && rooms.length === 0) {
      return <RoomCardSkeleton count={6} label={t(COPY.search.loading)} />;
    }
    if (error && rooms.length === 0) {
      return (
        <StatusNotice
          kind="error"
          title={error}
          hint={t(COPY.search.retry)}
          actionLabel={t(COPY.search.retry)}
          onAction={() => setReloadToken((token) => token + 1)}
        />
      );
    }
    if (currentRooms.length === 0) {
      return (
        <StatusNotice
          kind="empty"
          title={t(COPY.search.emptyTitle)}
          hint={accommodationType === 'homes' ? t(COPY.search.emptyHintHouse) : t(COPY.search.emptyHintHotel)}
          actionLabel={t(COPY.search.clear)}
          onAction={clearFilters}
        />
      );
    }
    return (
      <>
        <div className="rooms-grid">
          <RoomResult
            roomSearchResults={currentRooms}
            priceByMonth={showMonthly}
            stay={checkIn && checkOut ? { checkIn, checkOut, adults: Number(numAdults) || 1 } : null}
          />
        </div>
        {totalCount > roomsPerPage && (
          <div className="pagination-container">
            <Pagination
              itemsPerPage={roomsPerPage}
              totalItems={totalCount}
              currentPage={currentPage}
              paginate={paginate}
            />
          </div>
        )}
      </>
    );
  };

  return (
    <div className="rooms-page">
      <header className="rooms-page-header">
        <h1 className="page-title">
          {t(COPY.search.title)}
        </h1>
                    <p className="rooms-found-count" aria-live="polite">{foundLabel}. {t(COPY.common.pricesAre, priceCaption)}</p>
        <div className="rooms-sort">
          <label htmlFor="rooms-sort">{t(COPY.search.sort)}</label>
          <select id="rooms-sort" className="filter-select" value={sort} onChange={(e) => setSort(e.target.value)}
            aria-describedby={sort === 'checked' ? 'rooms-sort-hint' : undefined}>
            <option value="">{t(COPY.search.sortDefault)}</option>
            <option value="checked">{t(COPY.search.sortChecked)}</option>
            <option value="price">{t(COPY.search.sortPrice)}</option>
            <option value="rating">{t(COPY.search.sortRating)}</option>
          </select>
          {sort === 'checked' && <p id="rooms-sort-hint" className="price-period-hint">{t(COPY.search.sortCheckedHint)}</p>}
        </div>
        {accommodationType === 'homes' && (
          <div className="price-period-toggle" role="group" aria-label={t(COPY.search.pricePeriod)}>
            <button
              type="button"
              className={`kind-chip${!showMonthly ? ' is-active' : ''}`}
              aria-pressed={!showMonthly}
              onClick={() => setPriceByMonth(false)}
            >
              {t(COPY.search.nightPrice)}
            </button>
            <button
              type="button"
              className={`kind-chip${showMonthly ? ' is-active' : ''}`}
              aria-pressed={showMonthly}
              onClick={() => setPriceByMonth(true)}
            >
              {t(COPY.search.monthPrice)}
            </button>
            {showMonthly && <p className="price-period-hint">{t(COPY.search.monthHint)}</p>}
          </div>
        )}
      </header>

      <div className="kind-chips-bar" data-testid="mobile-housing-chips">
        <KindChips
          value={accommodationType}
          onChange={applyHousingType}
          options={HOUSING_CHIP_OPTIONS}
          ariaLabel={t(COPY.search.kindFilter)}
        />
      </div>

      <div className="rooms-container">
        <aside className={`filters-sidebar${filtersOpen ? ' is-open' : ''}`}>
          <button
            type="button"
            className="filters-toggle"
            onClick={() => setFiltersOpen((open) => !open)}
            aria-expanded={filtersOpen}
          >
            {t(COPY.search.filters)}
          </button>
          <div className="filter-section">
            <h2>{t(COPY.search.filters)}</h2>
            
            <div className="filter-group filter-group--housing">
              <DualLabel htmlFor="housing-type" phrase={COPY.search.housing} />
              <select
                id="housing-type"
                value={accommodationType}
                onChange={(e) => applyHousingType(e.target.value)}
                className="filter-select"
              >
                <option value="all">{t(COPY.search.all)}</option>
                <option value="hotels">{t(COPY.search.hotels)}</option>
                <option value="homes">{t(COPY.search.houses)}</option>
              </select>
            </div>
            
            <div className="filter-group filter-group--pair filter-group--guests">
              <span className="filter-legend">{t(COPY.search.guests)}</span>
              <div className="guest-range">
                <div className="guest-field">
                  <span className="filter-sublabel">{t(COPY.search.adults)}</span>
                  <select
                    value={numAdults}
                    onChange={(e) => setNumAdults(parseGuestValue(e.target.value))}
                    className="filter-select"
                    aria-label="Adults"
                  >
                    <option value="">{t(COPY.search.any)}</option>
                    {[1, 2, 3, 4, 5, 6].map((num) => (
                      <option key={num} value={num}>{num}</option>
                    ))}
                  </select>
                </div>
                <div className="guest-field">
                  <span className="filter-sublabel">{t(COPY.search.children)}</span>
                  <select
                    value={numChildren}
                    onChange={(e) => setNumChildren(parseGuestValue(e.target.value))}
                    className="filter-select"
                    aria-label="Children"
                  >
                    <option value="">{t(COPY.search.any)}</option>
                    {[0, 1, 2, 3, 4].map((num) => (
                      <option key={num} value={num}>{num}</option>
                    ))}
                  </select>
                </div>
              </div>
            </div>

            <div className="filter-group filter-group--pair filter-group--dates">
              <span className="filter-legend">{t(COPY.search.dates)}</span>
              <div className="guest-range">
                <div className="guest-field">
                  <span className="filter-sublabel">{t(COPY.search.checkIn)}</span>
                  <input
                    type="date"
                    value={checkIn}
                    onChange={(e) => setCheckIn(e.target.value)}
                    className="filter-input"
                    min={todayIso()}
                    aria-label="Check-in"
                  />
                </div>
                <div className="guest-field">
                  <span className="filter-sublabel">{t(COPY.search.checkOut)}</span>
                  <input
                    type="date"
                    value={checkOut}
                    onChange={(e) => setCheckOut(e.target.value)}
                    className="filter-input"
                    min={checkIn || todayIso()}
                    aria-label="Check-out"
                  />
                </div>
              </div>
            </div>

            <div className="filter-group filter-group--size">
              <span className="filter-legend">{t(COPY.search.size)}</span>
              <select
                value={selectedApartmentRooms}
                onChange={(e) => setSelectedApartmentRooms(e.target.value)}
                className="filter-select"
                aria-label="Apartment size"
              >
                <option value="">{t(COPY.search.any)}</option>
                {APARTMENT_ROOM_OPTIONS.map((option) => (
                  <option key={option.value} value={option.value}>
                    {t(option)}
                  </option>
                ))}
              </select>
            </div>

            {accommodationType !== 'homes' && (
            <div className="filter-group filter-group--roomtype">
              <span className="filter-legend">{t(COPY.search.roomType)}</span>
              <select 
                value={selectedRoomType} 
                onChange={(e) => setSelectedRoomType(e.target.value)}
                className="filter-select"
                aria-label="Room Type"
              >
                <option value="">{t(COPY.search.allTypes)}</option>
                {roomTypes.filter((type) => !isHouseRoomType(type)).map((type) => (
                  <option key={type} value={type}>
                    {roomTypeLabel(type, locale)}
                  </option>
                ))}
              </select>
            </div>
            )}

            <div className="filter-group filter-group--protect">
              <label className="filter-check">
                <input
                  type="checkbox"
                  checked={onlyProtected}
                  onChange={(e) => {
                    setOnlyProtected(e.target.checked);
                    setCurrentPage(1);
                  }}
                />
                {' '}🛡 {t(COPY.eventProtection.filter)}
              </label>
            </div>

            <AmenityFilterChips
              value={amenityFilter}
              onChange={(next) => {
                setAmenityFilter(next);
                setCurrentPage(1);
              }}
            />

            <div className="filter-group filter-group--rating">
              <span className="filter-legend">{t(COPY.search.rating)}</span>
              <select
                value={minRating}
                onChange={(e) => setMinRating(parseInt(e.target.value, 10))}
                className="filter-select"
                aria-label="Minimum Rating"
              >
                <option value={0}>{t(COPY.search.anyRating)}</option>
                {[5, 4, 3, 2, 1].map(rating => (
                  <option key={rating} value={rating}>
                    {t(COPY.search.stars, rating)}
                  </option>
                ))}
              </select>
            </div>

            <div className="filter-group filter-group--price filter-group--price">
              <span className="filter-legend">{t(showMonthly ? COPY.search.priceMonth : COPY.search.price, currency)}</span>
              <div className="price-range">
                <input
                  type="number"
                  value={minPrice}
                  onChange={(e) => setMinPrice(e.target.value)}
                  className="filter-input"
                  placeholder={t(COPY.search.minPrice, currency)}
                  min="0"
                />
                <span className="price-separator">-</span>
                <input
                  type="number"
                  value={maxPrice}
                  onChange={(e) => setMaxPrice(e.target.value)}
                  className="filter-input"
                  placeholder={t(COPY.search.maxPrice, currency)}
                  min={minPrice || "0"}
                />
              </div>
            </div>

            <div className="filter-group filter-group--city">
              <span className="filter-legend">{t(COPY.search.city)}</span>
              <select
                value={selectedCity}
                onChange={(e) => setSelectedCity(e.target.value)}
                className="filter-select"
                aria-label={t(COPY.search.city)}
              >
                <option value="">{t(COPY.search.allCities)}</option>
                {cityOptions.map((city) => (
                  <option key={city.value} value={city.value}>
                    {city.label}
                  </option>
                ))}
              </select>
            </div>

            <div className="filter-group filter-group--marz">
              <DualLabel htmlFor="stay-marz" phrase={COPY.search.marz} />
              <select
                id="stay-marz"
                value={selectedMarz}
                onChange={(e) => setSelectedMarz(e.target.value)}
                className="filter-select"
              >
                <option value="">{t(COPY.search.allMarzes)}</option>
                {marzOptions.map((marz) => (
                  <option key={marz.value} value={marz.value}>{marz.label}</option>
                ))}
              </select>
            </div>

            <div className="filter-group filter-group--stay">
              <DualLabel htmlFor="stay-tag" phrase={COPY.search.stay} />
              <select
                id="stay-tag"
                value={selectedStayTag}
                onChange={(e) => setSelectedStayTag(e.target.value)}
                className="filter-select"
              >
                {STAY_TAG_OPTIONS.map((option) => (
                  <option key={option.value || 'any'} value={option.value}>
                    {t(option)}
                  </option>
                ))}
              </select>
            </div>

            <button type="button" className="filter-reset" onClick={clearFilters}>
              {t(COPY.search.clear)}
            </button>
          </div>
        </aside>

        <main className="rooms-content">
          {renderResults()}
        </main>
      </div>
    </div>
  );
};

export default AllRoomsPage;
