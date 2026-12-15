import React, { useState, useEffect } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import ApiService from '../../service/ApiService';
import GeocodingService from '../../service/GeocodingService';
import Map from '../Map';
import ListingStayRulesFields from '../common/ListingStayRulesFields';
import { APARTMENT_ROOM_OPTIONS } from '../../constants/apartmentRooms';
import {
    DEFAULT_HOUSE_STAY_RULES,
    PROPERTY_KIND,
    PROPERTY_KIND_OPTIONS,
    appendListingKindFields,
    isHouseListing,
    stayRulesFromRoom
} from '../../constants/propertyKind';
import '../../styles/AddRoomPage.css';

const EditRoomPage = () => {
    const { roomId } = useParams();
    const navigate = useNavigate();
    const [roomDetails, setRoomDetails] = useState({
        roomPhotoUrl: '',
        roomType: '',
        roomPrice: '',
        roomDescription: '',
        address: '',
        city: '',
        latitude: 40.1777,
        longitude: 44.5127,
        hotelName: '',
        hotelId: '',
        propertyKind: PROPERTY_KIND.HOTEL,
        maxAdults: 1,
        maxChildren: 0,
        apartmentRooms: 1,
        ...DEFAULT_HOUSE_STAY_RULES
    });
    const [file, setFile] = useState(null);
    const [preview, setPreview] = useState(null);
    const [error, setError] = useState('');
    const [success, setSuccess] = useState('');
    const [hotels, setHotels] = useState([]);
    const [mapCenter, setMapCenter] = useState([40.1777, 44.5127]);
    const [isSearchingAddress, setIsSearchingAddress] = useState(false);

    useEffect(() => {
        const fetchRoomDetails = async () => {
            try {
                const response = await ApiService.getRoomById(roomId);
                const room = response.room;
                
                setRoomDetails({
                    roomPhotoUrl: room.roomPhotoUrl,
                    roomType: isHouseListing(room) ? 'House' : room.roomType,
                    roomPrice: room.roomPrice,
                    roomDescription: room.roomDescription,
                    address: room.address || '',
                    city: room.city || '',
                    latitude: room.latitude || 40.1777,
                    longitude: room.longitude || 44.5127,
                    hotelName: room.hotelName || '',
                    hotelId: room.hotelId ? String(room.hotelId) : '',
                    propertyKind: isHouseListing(room) ? PROPERTY_KIND.HOUSE : PROPERTY_KIND.HOTEL,
                    maxAdults: room.maxAdults || 1,
                    maxChildren: room.maxChildren || 0,
                    apartmentRooms: room.apartmentRooms || 1,
                    ...stayRulesFromRoom(room)
                });
                
                if (room.latitude && room.longitude) {
                    setMapCenter([room.latitude, room.longitude]);
                }
            } catch (error) {
                setError(error.response?.data?.message || error.message);
            }
        };
        fetchRoomDetails();
        ApiService.getAdminHotels()
            .then((response) => setHotels(response.hotelList || []))
            .catch(() => setHotels([]));
    }, [roomId]);

    const handleChange = (e) => {
        const { name, value } = e.target;
        setRoomDetails(prevState => ({
            ...prevState,
            [name]: name === 'maxAdults' || name === 'maxChildren' || name === 'apartmentRooms' || name === 'minNights'
                ? parseInt(value, 10)
                : value,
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
                : {})
        }));
    };

    const handleAddressChange = async (e) => {
        const { value } = e.target;
        setRoomDetails(prevState => ({
            ...prevState,
            address: value
        }));

        if (value.length > 5) {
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

    const handleUpdate = async () => {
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

        try {
            const formData = new FormData();
            formData.append('roomPrice', roomDetails.roomPrice.toString());
            formData.append('roomDescription', roomDetails.roomDescription);
            formData.append('address', roomDetails.address || '');
            formData.append('city', roomDetails.city || 'Unknown');
            formData.append('latitude', roomDetails.latitude?.toString() || '');
            formData.append('longitude', roomDetails.longitude?.toString() || '');
            formData.append('hotelName', roomDetails.hotelName || '');
            if (roomDetails.propertyKind !== PROPERTY_KIND.HOUSE && roomDetails.hotelId) {
                formData.append('hotelId', roomDetails.hotelId);
            }
            formData.append('maxAdults', roomDetails.maxAdults.toString());
            formData.append('maxChildren', roomDetails.maxChildren.toString());
            formData.append('apartmentRooms', String(roomDetails.apartmentRooms || 1));
            appendListingKindFields(formData, roomDetails);

            if (file) {
                formData.append('photo', file);
            }

            console.log('Sending update with data:', {
                roomType: roomDetails.roomType,
                roomPrice: roomDetails.roomPrice,
                maxAdults: roomDetails.maxAdults,
                maxChildren: roomDetails.maxChildren
            });

            const result = await ApiService.updateRoom(roomId, formData);
            console.log('Update response:', result);

            if (result.statusCode === 200) {
                setSuccess('Room updated successfully.');
                
                try {
                    const response = await ApiService.getRoomById(roomId);
                    console.log('Reloaded room data:', response.room);
                    setRoomDetails({
                        roomPhotoUrl: response.room.roomPhotoUrl,
                        roomType: isHouseListing(response.room) ? 'House' : response.room.roomType,
                        roomPrice: response.room.roomPrice,
                        roomDescription: response.room.roomDescription,
                        address: response.room.address || '',
                        city: response.room.city || '',
                        latitude: response.room.latitude || 40.1777,
                        longitude: response.room.longitude || 44.5127,
                        hotelName: response.room.hotelName || '',
                        hotelId: response.room.hotelId ? String(response.room.hotelId) : '',
                        propertyKind: isHouseListing(response.room) ? PROPERTY_KIND.HOUSE : PROPERTY_KIND.HOTEL,
                        maxAdults: response.room.maxAdults || 1,
                        maxChildren: response.room.maxChildren || 0,
                        apartmentRooms: response.room.apartmentRooms || 1,
                        ...stayRulesFromRoom(response.room)
                    });
                } catch (error) {
                    console.error('Error reloading room data:', error);
                }

                setTimeout(() => {
                    setSuccess('');
                    navigate('/admin/manage-rooms');
                }, 3000);
            }
        } catch (error) {
            console.error('Error updating room:', error);
            setError(error.response?.data?.message || error.message);
            setTimeout(() => setError(''), 5000);
        }
    };

    const handleDelete = async () => {
        if (window.confirm('Do you want to delete this room?')) {
            try {
                const result = await ApiService.deleteAdminModeratedRoom(roomId);
                if (result.statusCode === 200) {
                    setSuccess('Room Deleted successfully.');
                    
                    setTimeout(() => {
                        setSuccess('');
                        navigate('/admin/manage-rooms');
                    }, 3000);
                }
            } catch (error) {
                setError(error.response?.data?.message || error.message);
                setTimeout(() => setError(''), 5000);
            }
        }
    };

    return (
        <div className="edit-room-container">
            <h2>Edit Room</h2>
            {error && <p className="error-message">{error}</p>}
            {success && <p className="success-message">{success}</p>}
            {roomId && (
                <button
                    type="button"
                    className="ghost-link"
                    onClick={() => navigate(`/admin/rooms/${roomId}/calendar`)}
                >
                    Occupancy calendar
                </button>
            )}
            <div className="edit-room-form">
                <div className="form-group">
                    {preview ? (
                        <img src={preview} alt="Room Preview" className="room-photo-preview" />
                    ) : (
                        roomDetails.roomPhotoUrl && (
                            <img src={roomDetails.roomPhotoUrl} alt="Room" className="room-photo" />
                        )
                    )}
                    <input
                        type="file"
                        name="roomPhoto"
                        onChange={handleFileChange}
                    />
                </div>
                {roomDetails.propertyKind !== PROPERTY_KIND.HOUSE && (
                    <div className="form-group">
                        <label>Room Type</label>
                        <input
                            type="text"
                            name="roomType"
                            value={roomDetails.roomType}
                            onChange={handleChange}
                        />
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
                <div className="form-group">
                    <label>What are you listing?</label>
                    <select name="propertyKind" value={roomDetails.propertyKind} onChange={handleChange}>
                        {PROPERTY_KIND_OPTIONS.map((option) => (
                            <option key={option.value} value={option.value}>{option.label}</option>
                        ))}
                    </select>
                </div>
                <div className="form-group">
                    <label>{roomDetails.propertyKind === PROPERTY_KIND.HOUSE ? 'House name' : 'Hotel'}</label>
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
                {roomDetails.propertyKind === PROPERTY_KIND.HOUSE && (
                    <ListingStayRulesFields values={roomDetails} onChange={handleChange} />
                )}
                <div className="form-group">
                    <label>Price per night (USD)</label>
                    <input
                        type="number"
                        name="roomPrice"
                        value={roomDetails.roomPrice}
                        onChange={handleChange}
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
                    ></textarea>
                </div>

                <div className="form-group">
                    <label>Address</label>
                    <input
                        type="text"
                        name="address"
                        value={roomDetails.address}
                        onChange={handleAddressChange}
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
                    <Map 
                        position={mapCenter}
                        zoom={15}
                        onClick={handleMapClick}
                        title={roomDetails.address || "Selected location"}
                    />
                </div>

                <div className="form-group">
                    <label>Maximum Adults</label>
                    <input
                        type="number"
                        name="maxAdults"
                        value={roomDetails.maxAdults}
                        onChange={handleChange}
                        min="1"
                        required
                    />
                </div>

                <div className="form-group">
                    <label>Maximum Children</label>
                    <input
                        type="number"
                        name="maxChildren"
                        value={roomDetails.maxChildren}
                        onChange={handleChange}
                        min="0"
                        required
                    />
                </div>

                <div className="button-group">
                    <button className="update-button" onClick={handleUpdate}>Update Room</button>
                    <button className="delete-button" onClick={handleDelete}>Delete Room</button>
                </div>
            </div>
        </div>
    );
};

export default EditRoomPage;
