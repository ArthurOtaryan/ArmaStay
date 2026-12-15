import React, { useState, useEffect } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import ApiService from '../../service/ApiService';
import GeocodingService from '../../service/GeocodingService';
import Map from '../Map';
import ListingStayRulesFields from '../common/ListingStayRulesFields';
import { APARTMENT_ROOM_OPTIONS } from '../../constants/apartmentRooms';
import {
    DEFAULT_HOUSE_STAY_RULES,
    PROPERTY_KIND,
    PROPERTY_KIND_OPTIONS,
    appendListingKindFields
} from '../../constants/propertyKind';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import '../../styles/AddRoomPage.css';

const AddRoomPage = () => {
    const { t } = useUiLocale();
    const navigate = useNavigate();
    const [searchParams] = useSearchParams();
    const [hotels, setHotels] = useState([]);
    const [roomDetails, setRoomDetails] = useState({
        roomPhotoUrl: '',
        roomType: '',
        roomPrice: '',
        roomDescription: '',
        address: '',
        city: '',
        latitude: '',
        longitude: '',
        maxAdults: 1,
        maxChildren: 0,
        apartmentRooms: 1,
        hotelName: '',
        hotelId: searchParams.get('hotelId') || '',
        propertyKind: PROPERTY_KIND.HOTEL,
        ...DEFAULT_HOUSE_STAY_RULES
    });
    const [file, setFile] = useState(null);
    const [preview, setPreview] = useState(null);
    const [error, setError] = useState('');
    const [success, setSuccess] = useState('');
    const [roomTypes, setRoomTypes] = useState([]);
    const [newRoomType, setNewRoomType] = useState(false);
    const [mapCenter, setMapCenter] = useState([40.1777, 44.5127]);
    const [isSearchingAddress, setIsSearchingAddress] = useState(false);

    useEffect(() => {
        const fetchLookups = async () => {
            try {
                const types = await ApiService.getRoomTypes();
                setRoomTypes(types);
            } catch (error) {
                console.error('Error fetching room types:', error.message);
            }
            try {
                const response = await ApiService.getAdminHotels();
                const list = response.hotelList || [];
                setHotels(list);
                const presetId = searchParams.get('hotelId');
                if (presetId) {
                    const match = list.find((hotel) => String(hotel.id) === String(presetId));
                    if (match) {
                        setRoomDetails((prev) => ({
                            ...prev,
                            hotelId: String(match.id),
                            hotelName: match.name,
                            city: prev.city || match.city || '',
                            address: prev.address || match.address || ''
                        }));
                    }
                }
            } catch (error) {
                console.error('Error fetching hotels:', error.message);
            }
        };
        fetchLookups();
    }, [searchParams]);

    const handleChange = async (e) => {
        const { name, value } = e.target;
        setRoomDetails(prevState => ({
            ...prevState,
            [name]: value,
            ...(name === 'propertyKind' && value === PROPERTY_KIND.HOUSE
                ? {
                    roomType: 'House',
                    hotelId: '',
                    minNights: prevState.minNights || DEFAULT_HOUSE_STAY_RULES.minNights,
                    checkInTime: prevState.checkInTime || DEFAULT_HOUSE_STAY_RULES.checkInTime,
                    checkOutTime: prevState.checkOutTime || DEFAULT_HOUSE_STAY_RULES.checkOutTime,
                    cancellationPolicy: prevState.cancellationPolicy || DEFAULT_HOUSE_STAY_RULES.cancellationPolicy,
                    securityDeposit: prevState.securityDeposit || DEFAULT_HOUSE_STAY_RULES.securityDeposit
                }
                : name === 'propertyKind'
                    ? { roomType: prevState.roomType === 'House' ? '' : prevState.roomType }
                    : {})
        }));

        if (name === 'address' && value.length > 5) {
            try {
                setIsSearchingAddress(true);
                const coordinates = await GeocodingService.getCoordinates(value);
                setRoomDetails(prevState => ({
                    ...prevState,
                    latitude: coordinates.latitude,
                    longitude: coordinates.longitude,
                    city: coordinates.city
                }));
                setMapCenter([coordinates.latitude, coordinates.longitude]);
                setError('');
            } catch (error) {
                setError('Could not find coordinates for this address. Please try a more specific address.');
            } finally {
                setIsSearchingAddress(false);
            }
        }
    };

    const handleRoomTypeChange = (e) => {
        if (e.target.value === 'new') {
            setNewRoomType(true);
            setRoomDetails(prevState => ({ ...prevState, roomType: '' }));
        } else {
            setNewRoomType(false);
            setRoomDetails(prevState => ({ ...prevState, roomType: e.target.value }));
        }
    };

    const handleFileChange = (e) => {
        const selectedFile = e.target.files[0];
        if (selectedFile) {
            setFile(selectedFile);
            setPreview(URL.createObjectURL(selectedFile));
        } else {
            setFile(null);
            setPreview(null);
        }
    };

    const handleMapClick = async (position) => {
        try {
            setIsSearchingAddress(true);
            const result = await GeocodingService.getAddress(position[0], position[1]);
            setRoomDetails(prevState => ({
                ...prevState,
                latitude: result.latitude,
                longitude: result.longitude,
                address: result.address,
                city: result.city
            }));
            setMapCenter([result.latitude, result.longitude]);
            setError('');
        } catch (error) {
            setError('Could not get address for selected location. Please try a different point.');
        } finally {
            setIsSearchingAddress(false);
        }
    };

    const addRoom = async () => {
        const isHouse = roomDetails.propertyKind === PROPERTY_KIND.HOUSE;
        if ((!isHouse && !roomDetails.roomType) || !roomDetails.roomPrice || !roomDetails.roomDescription || !roomDetails.address) {
            setError('Please fill in all required fields');
            setTimeout(() => setError(''), 5000);
            return;
        }

        if (!roomDetails.maxAdults || roomDetails.maxAdults < 1) {
            setError('Maximum number of adults must be at least 1');
            setTimeout(() => setError(''), 5000);
            return;
        }

        if (roomDetails.maxChildren < 0) {
            setError('Maximum number of children cannot be negative');
            setTimeout(() => setError(''), 5000);
            return;
        }

        if (!window.confirm('Do you want to add this room?')) {
            return;
        }

        try {
            const formData = new FormData();
            formData.append('roomPrice', roomDetails.roomPrice);
            formData.append('roomDescription', roomDetails.roomDescription);
            formData.append('address', roomDetails.address);
            formData.append('city', roomDetails.city || 'Unknown');
            formData.append('latitude', roomDetails.latitude);
            formData.append('longitude', roomDetails.longitude);
            formData.append('maxAdults', roomDetails.maxAdults);
            formData.append('maxChildren', roomDetails.maxChildren);
            formData.append('apartmentRooms', roomDetails.apartmentRooms);
            formData.append('hotelName', roomDetails.hotelName || '');
            if (roomDetails.propertyKind !== PROPERTY_KIND.HOUSE && roomDetails.hotelId) {
                formData.append('hotelId', roomDetails.hotelId);
            }
            appendListingKindFields(formData, roomDetails);

            if (file) {
                formData.append('photo', file);
            }

            const result = await ApiService.addRoom(formData);
            if (result.statusCode === 200) {
                setSuccess('Room added successfully');
                setTimeout(() => {
                    setSuccess('');
                    navigate('/admin/manage-rooms');
                }, 3000);
            }
        } catch (error) {
            setError(error.response?.data?.message || error.message);
            setTimeout(() => setError(''), 5000);
        }
    };

    return (
        <div className="edit-room-container">
            <h2>{t(COPY.listing.addListing)}</h2>
            {error && <p className="error-message">{error}</p>}
            {success && <p className="success-message">{success}</p>}
            <div className="edit-room-form">
                <div className="form-group">
                    <label>{t(COPY.listing.photo)}</label>
                    {preview && (
                        <img src={preview} alt="Room Preview" className="room-photo-preview" />
                    )}
                    <input
                        type="file"
                        name="roomPhoto"
                        onChange={handleFileChange}
                        accept="image/*"
                    />
                </div>

                <div className="form-group">
                    <label>{t(COPY.listing.what)}</label>
                    <select name="propertyKind" value={roomDetails.propertyKind} onChange={handleChange}>
                        {PROPERTY_KIND_OPTIONS.map((option) => (
                            <option key={option.value} value={option.value}>{t(option)}</option>
                        ))}
                    </select>
                </div>

                <div className="form-group">
                    <label>{roomDetails.propertyKind === PROPERTY_KIND.HOUSE ? t(COPY.listing.houseName) : t(COPY.listing.hotel)}</label>
                    {roomDetails.propertyKind === PROPERTY_KIND.HOUSE ? (
                        <input
                            type="text"
                            name="hotelName"
                            value={roomDetails.hotelName}
                            onChange={handleChange}
                            placeholder="e.g. Garden House in Dilijan"
                        />
                    ) : (
                        <>
                            <select
                                name="hotelId"
                                value={roomDetails.hotelId}
                                onChange={(event) => {
                                    const hotel = hotels.find((item) => String(item.id) === event.target.value);
                                    setRoomDetails((prev) => ({
                                        ...prev,
                                        hotelId: event.target.value,
                                        hotelName: hotel?.name || '',
                                        city: hotel?.city || prev.city,
                                        address: hotel?.address || prev.address
                                    }));
                                }}
                            >
                                <option value="">Select a hotel</option>
                                {hotels.map((hotel) => (
                                    <option key={hotel.id} value={hotel.id}>
                                        {hotel.name}{hotel.city ? ` · ${hotel.city}` : ''}
                                    </option>
                                ))}
                            </select>
                            <button type="button" className="ghost-link" onClick={() => navigate('/admin/manage-hotels')}>
                                Create hotel first
                            </button>
                        </>
                    )}
                </div>

                {roomDetails.propertyKind !== PROPERTY_KIND.HOUSE && (
                    <div className="form-group">
                        <label>Room Type</label>
                        <select value={roomDetails.roomType} onChange={handleRoomTypeChange}>
                            <option value="">Select Room Type</option>
                            {roomTypes.filter((type) => String(type).toLowerCase() !== 'house').map(type => (
                                <option key={type} value={type}>{type}</option>
                            ))}
                            <option value="new">Other (specify)</option>
                        </select>
                        {newRoomType && (
                            <input
                                type="text"
                                name="roomType"
                                placeholder="Enter new room type"
                                value={roomDetails.roomType}
                                onChange={handleChange}
                            />
                        )}
                    </div>
                )}

                <div className="form-group">
                    <label>Apartment size</label>
                    <select
                        name="apartmentRooms"
                        value={roomDetails.apartmentRooms}
                        onChange={handleChange}
                    >
                        {APARTMENT_ROOM_OPTIONS.map((option) => (
                            <option key={option.value} value={option.value}>{option.label}</option>
                        ))}
                    </select>
                </div>

                {roomDetails.propertyKind === PROPERTY_KIND.HOUSE && (
                    <ListingStayRulesFields values={roomDetails} onChange={handleChange} />
                )}

                <div className="form-group">
                    <label>Price per Night (USD)</label>
                    <input
                        type="number"
                        name="roomPrice"
                        value={roomDetails.roomPrice}
                        onChange={handleChange}
                        placeholder="Enter price per night"
                        min="0"
                        step="0.01"
                    />
                </div>

                <div className="form-group">
                    <label>Room Description</label>
                    <textarea
                        name="roomDescription"
                        value={roomDetails.roomDescription}
                        onChange={handleChange}
                        placeholder="Enter room description"
                    ></textarea>
                </div>

                <div className="form-group">
                    <label>Address</label>
                    <input
                        type="text"
                        name="address"
                        value={roomDetails.address}
                        onChange={handleChange}
                        placeholder="Enter room address"
                    />
                    {isSearchingAddress && <p className="searching-message">Searching coordinates...</p>}
                </div>

                <div className="form-group">
                    <label>City (Auto-detected in English)</label>
                    <input
                        type="text"
                        name="city"
                        value={roomDetails.city}
                        readOnly
                        className="readonly-input"
                        placeholder="City will be detected automatically in English"
                    />
                </div>

                <div className="form-group">
                    <label>Maximum Adults</label>
                    <input
                        type="number"
                        name="maxAdults"
                        min="1"
                        required
                        value={roomDetails.maxAdults}
                        onChange={handleChange}
                        placeholder="Enter maximum number of adults"
                    />
                </div>

                <div className="form-group">
                    <label>Maximum Children</label>
                    <input
                        type="number"
                        name="maxChildren"
                        min="0"
                        required
                        value={roomDetails.maxChildren}
                        onChange={handleChange}
                        placeholder="Enter maximum number of children"
                    />
                </div>

                <div className="form-group">
                    <Map 
                        position={mapCenter}
                        zoom={15}
                        onClick={handleMapClick}
                        title={roomDetails.address || "Selected location"}
                    />
                </div>

                <button className="update-button" onClick={addRoom}>{t(COPY.listing.addRoom)}</button>
            </div>
        </div>
    );
};

export default AddRoomPage;
