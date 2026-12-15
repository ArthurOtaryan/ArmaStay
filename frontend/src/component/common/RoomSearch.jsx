import React, { useState, useEffect, useMemo } from 'react';
import { useNavigate } from 'react-router-dom';
import ApiService from '../../service/ApiService';
import { APARTMENT_ROOM_OPTIONS } from '../../constants/apartmentRooms';
import { COPY, SEARCH_KIND_CHIP_OPTIONS } from '../../constants/uiCopy';
import { labeledCities } from '../../constants/geoLabels';
import { useUiLocale } from '../../context/UiLocaleContext';
import DualLabel from './DualLabel';
import KindChips from './KindChips';
import '../../styles/common.css';

const todayIso = () => new Date().toISOString().split('T')[0];

const RoomSearch = () => {
    const { t, locale } = useUiLocale();
    const navigate = useNavigate();
    const [cities, setCities] = useState([]);
    const [searchParams, setSearchParams] = useState({
        city: '',
        checkIn: '',
        checkOut: '',
        guests: '',
        propertyKind: '',
        apartmentRooms: ''
    });

    useEffect(() => {
        const fetchCities = async () => {
            try {
                const cityList = await ApiService.getCities();
                setCities(Array.isArray(cityList) ? cityList : []);
            } catch (error) {
                console.error('Error fetching cities:', error);
            }
        };

        fetchCities();
    }, []);

    const cityOptions = useMemo(() => labeledCities(cities, locale), [cities, locale]);

    const handleChange = (e) => {
        const { name, value } = e.target;
        setSearchParams((prev) => ({
            ...prev,
            [name]: value
        }));
    };

    const handleSubmit = (e) => {
        e.preventDefault();
        const params = new URLSearchParams();
        if (searchParams.city) {
            params.set('city', searchParams.city);
        }
        if (searchParams.checkIn && searchParams.checkOut) {
            params.set('checkIn', searchParams.checkIn);
            params.set('checkOut', searchParams.checkOut);
        }
        if (searchParams.guests) {
            params.set('guests', searchParams.guests);
        }
        if (searchParams.propertyKind) {
            params.set('propertyKind', searchParams.propertyKind);
        }
        if (searchParams.apartmentRooms) {
            params.set('apartmentRooms', searchParams.apartmentRooms);
        }
        const query = params.toString();
        navigate(query ? `/rooms?${query}` : '/rooms');
    };

    return (
        <div className="room-search-container">
            <form onSubmit={handleSubmit} className="room-search-form">
                <div className="search-kind-row">
                    <span className="search-kind-label">
                        {t(COPY.search.housing)}
                    </span>
                    <KindChips
                        value={searchParams.propertyKind}
                        onChange={(value) => setSearchParams((prev) => ({ ...prev, propertyKind: value }))}
                        options={SEARCH_KIND_CHIP_OPTIONS}
                        ariaLabel="Housing Type"
                    />
                </div>
                <div className="search-row">
                    <div className="search-field">
                        <DualLabel htmlFor="search-city" phrase={COPY.search.city} />
                        <select
                            id="search-city"
                            name="city"
                            value={searchParams.city}
                            onChange={handleChange}
                        >
                            <option value="">{t(COPY.search.allCities)}</option>
                            {cityOptions.map((city) => (
                                <option key={city.value} value={city.value}>{city.label}</option>
                            ))}
                        </select>
                    </div>
                    <div className="search-field">
                        <DualLabel htmlFor="search-check-in" phrase={COPY.search.checkIn} />
                        <input
                            id="search-check-in"
                            type="date"
                            name="checkIn"
                            value={searchParams.checkIn}
                            onChange={handleChange}
                            min={todayIso()}
                        />
                    </div>
                    <div className="search-field">
                        <DualLabel htmlFor="search-check-out" phrase={COPY.search.checkOut} />
                        <input
                            id="search-check-out"
                            type="date"
                            name="checkOut"
                            value={searchParams.checkOut}
                            onChange={handleChange}
                            min={searchParams.checkIn || todayIso()}
                        />
                    </div>
                    <div className="search-field">
                        <DualLabel htmlFor="search-guests" phrase={COPY.search.guests} />
                        <select
                            id="search-guests"
                            name="guests"
                            value={searchParams.guests}
                            onChange={handleChange}
                        >
                            <option value="">{t(COPY.search.any)}</option>
                            {[1, 2, 3, 4, 5, 6, 7, 8].map((num) => (
                                <option key={num} value={num}>
                                    {t(COPY.search.guestCount, num)}
                                </option>
                            ))}
                        </select>
                    </div>
                    <div className="search-field">
                        <DualLabel htmlFor="search-apartment-rooms" phrase={COPY.search.size} />
                        <select
                            id="search-apartment-rooms"
                            name="apartmentRooms"
                            value={searchParams.apartmentRooms}
                            onChange={handleChange}
                        >
                            <option value="">{t(COPY.search.any)}</option>
                            {APARTMENT_ROOM_OPTIONS.map((option) => (
                                <option key={option.value} value={option.value}>
                                    {t(option)}
                                </option>
                            ))}
                        </select>
                    </div>
                    <div className="search-field search-submit">
                        <span className="search-submit-spacer" aria-hidden="true" />
                        <button type="submit" className="search-button">
                            {t(COPY.search.submit)}
                        </button>
                    </div>
                </div>
            </form>
        </div>
    );
};

export default RoomSearch;
