import React, { useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import ApiService from '../../service/ApiService';
import GeocodingService from '../../service/GeocodingService';
import Map from '../Map';
import ListingStayRulesFields from '../common/ListingStayRulesFields';
import { APARTMENT_ROOM_OPTIONS } from '../../constants/apartmentRooms';
import {
    DEFAULT_HOUSE_STAY_RULES,
    HOTEL_ROOM_TYPES,
    PROPERTY_KIND,
    PROPERTY_KIND_OPTIONS,
    appendListingKindFields,
    isHouseListing,
    stayRulesFromRoom
} from '../../constants/propertyKind';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import '../../styles/AddRoomPage.css';
import '../../styles/landlord.css';
import EventProtectionToggle from './EventProtectionToggle';
import AmenityPicker from '../common/AmenityPicker';
import { selectionFromRoom, serializeSelection } from '../../service/amenityCatalog';

const emptyDetails = {
    hotelName: '',
    roomType: 'House',
    roomPrice: '',
    roomDescription: '',
    address: '',
    city: '',
    latitude: '',
    longitude: '',
    maxAdults: 1,
    maxChildren: 0,
    apartmentRooms: 1,
    propertyKind: PROPERTY_KIND.HOUSE,
    ...DEFAULT_HOUSE_STAY_RULES
};

const LandlordListingFormPage = () => {
    const { roomId } = useParams();
    const isEdit = Boolean(roomId);
    const navigate = useNavigate();
    const [roomDetails, setRoomDetails] = useState(emptyDetails);
    const [roomTypes, setRoomTypes] = useState(HOTEL_ROOM_TYPES);
    const [newRoomType, setNewRoomType] = useState(false);
    const [photoFiles, setPhotoFiles] = useState([]);
    const [primaryIndex, setPrimaryIndex] = useState(0);
    const [existingImages, setExistingImages] = useState([]);
    const [mapCenter, setMapCenter] = useState([40.1777, 44.5127]);
    const [isSearchingAddress, setIsSearchingAddress] = useState(false);
    const [error, setError] = useState('');
    const [success, setSuccess] = useState('');
    const [saving, setSaving] = useState(false);
    const [eventProtection, setEventProtection] = useState(false);
    const [amenities, setAmenities] = useState({});

    useEffect(() => {
        const load = async () => {
            try {
                const types = await ApiService.getRoomTypes();
                const list = (Array.isArray(types) && types.length ? [...types] : [...HOTEL_ROOM_TYPES])
                    .filter((type) => String(type).toLowerCase() !== 'house');
                setRoomTypes(list);
            } catch (err) {
                console.error(err);
            }
            if (!isEdit) {
                return;
            }
            try {
                const response = await ApiService.getLandlordRoom(roomId);
                const room = response.room;
                if (!room) {
                    setError('Listing not found');
                    return;
                }
                setRoomDetails({
                    hotelName: room.hotelName || '',
                    roomType: isHouseListing(room) ? 'House' : (room.roomType || ''),
                    roomPrice: room.roomPrice || '',
                    roomDescription: room.roomDescription || '',
                    address: room.address || '',
                    city: room.city || '',
                    latitude: room.latitude || '',
                    longitude: room.longitude || '',
                    maxAdults: room.maxAdults ?? 1,
                    maxChildren: room.maxChildren ?? 0,
                    apartmentRooms: room.apartmentRooms || 1,
                    propertyKind: isHouseListing(room) ? PROPERTY_KIND.HOUSE : PROPERTY_KIND.HOTEL,
                    ...stayRulesFromRoom(room)
                });
                setEventProtection(Boolean(room.eventProtection));
                setAmenities(selectionFromRoom(room));
                const images = [...(room.images || [])].sort((a, b) => (a.displayOrder ?? 0) - (b.displayOrder ?? 0));
                setExistingImages(images);
                if (room.latitude && room.longitude) {
                    setMapCenter([room.latitude, room.longitude]);
                }
            } catch (err) {
                setError(ApiService.apiErrorMessage(err, 'Could not load listing'));
            }
        };
        load();
    }, [isEdit, roomId]);

    const showError = (message) => {
        setError(message);
        window.scrollTo({ top: 0, behavior: 'smooth' });
    };

    const isAllowedPhoto = (file) => {
        const type = (file.type || '').toLowerCase();
        const name = (file.name || '').toLowerCase();
        return /image\/(jpeg|jpg|pjpeg|png|webp)/.test(type)
            || /\.(jpe?g|png|webp)$/.test(name);
    };

    const handleChange = async (e) => {
        const { name, value } = e.target;
        setRoomDetails((prev) => ({ ...prev, [name]: value }));
        setError('');

        if (name !== 'address' || value.length <= 5) {
            return;
        }
        try {
            setIsSearchingAddress(true);
            const coordinates = await GeocodingService.getCoordinates(value);
            setRoomDetails((prev) => ({
                ...prev,
                latitude: coordinates.latitude,
                longitude: coordinates.longitude,
                city: coordinates.city || prev.city
            }));
            setMapCenter([coordinates.latitude, coordinates.longitude]);
        } catch (err) {
            showError('Could not find coordinates for this address. You can still type the city manually.');
        } finally {
            setIsSearchingAddress(false);
        }
    };

    const handleRoomTypeChange = (e) => {
        if (e.target.value === 'new') {
            setNewRoomType(true);
            setRoomDetails((prev) => ({ ...prev, roomType: '' }));
        } else {
            setNewRoomType(false);
            setRoomDetails((prev) => ({ ...prev, roomType: e.target.value }));
        }
    };

    const handleMapClick = async (position) => {
        try {
            setIsSearchingAddress(true);
            const result = await GeocodingService.getAddress(position[0], position[1]);
            setRoomDetails((prev) => ({
                ...prev,
                latitude: result.latitude,
                longitude: result.longitude,
                address: result.address,
                city: result.city || prev.city
            }));
            setMapCenter([result.latitude, result.longitude]);
        } catch (err) {
            showError('Could not get address for selected location.');
        } finally {
            setIsSearchingAddress(false);
        }
    };

    const remainingSlots = 10 - existingImages.length - photoFiles.length;

    const handleFileChange = (e) => {
        const selected = Array.from(e.target.files || []);
        e.target.value = '';
        if (!selected.length) {
            return;
        }
        const allowed = selected.filter(isAllowedPhoto);
        if (allowed.length !== selected.length) {
            showError('Only JPEG, PNG and WebP images are allowed');
        }
        if (!allowed.length) {
            return;
        }
        const next = [...photoFiles, ...allowed].slice(0, Math.max(0, remainingSlots + photoFiles.length));
        setPhotoFiles(next);
        if (primaryIndex >= next.length) {
            setPrimaryIndex(0);
        }
    };

    const removeDraftPhoto = (index) => {
        setPhotoFiles((prev) => prev.filter((_, i) => i !== index));
        setPrimaryIndex((prev) => (index === prev ? 0 : index < prev ? prev - 1 : prev));
    };

    const appendListingFields = (formData) => {
        formData.append('hotelName', roomDetails.hotelName.trim());
        formData.append('roomPrice', roomDetails.roomPrice);
        formData.append('roomDescription', roomDetails.roomDescription || '');
        formData.append('address', roomDetails.address.trim());
        formData.append('city', roomDetails.city.trim());
        formData.append('maxAdults', roomDetails.maxAdults);
        formData.append('maxChildren', roomDetails.maxChildren);
        formData.append('apartmentRooms', roomDetails.apartmentRooms);
        // Always sent, so unticking everything clears the list (AMN-2).
        formData.append('amenities', serializeSelection(amenities));
        appendListingKindFields(formData, roomDetails);
        if (roomDetails.latitude !== '' && roomDetails.latitude != null) {
            formData.append('latitude', roomDetails.latitude);
        }
        if (roomDetails.longitude !== '' && roomDetails.longitude != null) {
            formData.append('longitude', roomDetails.longitude);
        }
    };

    const isHouse = roomDetails.propertyKind === PROPERTY_KIND.HOUSE;
    const { t } = useUiLocale();

    const validate = () => {
        if (!roomDetails.propertyKind || !roomDetails.hotelName.trim() || !roomDetails.roomPrice
            || !roomDetails.address.trim() || !roomDetails.city.trim()) {
            showError('Please fill in property kind, name, price, city and address');
            return false;
        }
        if (!isHouse && !roomDetails.roomType.trim()) {
            showError('Please choose a hotel room type');
            return false;
        }
        if (!isEdit && photoFiles.length === 0) {
            showError('Please upload at least one JPEG, PNG or WebP photo');
            return false;
        }
        return true;
    };

    const handleSubmit = async (e) => {
        e.preventDefault();
        if (!validate()) {
            return;
        }
        setSaving(true);
        setError('');
        try {
            if (isEdit) {
                const formData = new FormData();
                appendListingFields(formData);
                const updateResult = await ApiService.updateLandlordRoom(roomId, formData);
                if (updateResult.statusCode !== 200) {
                    throw new Error(updateResult.message || 'Could not save listing');
                }
                if (photoFiles.length) {
                    const photos = new FormData();
                    photoFiles.forEach((file) => photos.append('photos', file));
                    const photoResult = await ApiService.addLandlordImages(roomId, photos);
                    if (photoResult.statusCode !== 200) {
                        throw new Error(photoResult.message || 'Listing saved, but photos failed');
                    }
                }
                setSuccess('Saved. The listing is pending admin review.');
            } else {
                const formData = new FormData();
                appendListingFields(formData);
                photoFiles.forEach((file) => formData.append('photos', file));
                formData.append('primaryIndex', String(primaryIndex || 0));
                const result = await ApiService.createLandlordRoom(formData);
                if (result.statusCode !== 200) {
                    throw new Error(result.message || 'Could not create listing');
                }
                setSuccess('Listing submitted for review.');
            }
            setTimeout(() => navigate('/landlord'), 1200);
        } catch (err) {
            showError(ApiService.apiErrorMessage(err, 'Could not save listing'));
        } finally {
            setSaving(false);
        }
    };

    const handleSetPrimary = async (imageId) => {
        try {
            const response = await ApiService.setLandlordPrimaryImage(roomId, imageId);
            if (response.room?.images) {
                setExistingImages([...response.room.images].sort((a, b) => (a.displayOrder ?? 0) - (b.displayOrder ?? 0)));
            }
        } catch (err) {
            setError(err.response?.data?.message || err.message);
        }
    };

    const handleDeleteImage = async (imageId) => {
        if (existingImages.length <= 1) {
            setError('Cannot delete the last photo');
            return;
        }
        try {
            const response = await ApiService.deleteLandlordImage(roomId, imageId);
            if (response.statusCode === 200) {
                const next = existingImages.filter((image) => image.id !== imageId);
                setExistingImages(next);
            } else {
                setError(response.message);
            }
        } catch (err) {
            setError(err.response?.data?.message || err.message);
        }
    };

    const moveImage = async (index, direction) => {
        const next = [...existingImages];
        const target = index + direction;
        if (target < 0 || target >= next.length) {
            return;
        }
        [next[index], next[target]] = [next[target], next[index]];
        setExistingImages(next);
        try {
            await ApiService.reorderLandlordImages(
                roomId,
                next.map((image, order) => ({ imageId: image.id, displayOrder: order }))
            );
        } catch (err) {
            setError(err.response?.data?.message || err.message);
        }
    };

    return (
        <div className="listing-form-page">
            <h2>{isEdit ? t(COPY.listing.editTitle) : t(COPY.listing.newTitle)}</h2>
            <p className="landlord-subtitle">
                {isEdit ? t(COPY.listing.editLead) : t(COPY.listing.newLead)}
            </p>
            {error && <p className="error-message">{error}</p>}
            {success && <p className="success-message">{success}</p>}
            {isEdit && <p className="pending-hint">{t(COPY.listing.coverHint)}</p>}
            {isEdit && (
                <p className="landlord-subtitle">
                    <button type="button" className="ghost-btn" onClick={() => navigate(`/landlord/listings/${roomId}/calendar`)}>
                        {t(COPY.landlord.calendar)}
                    </button>
                </p>
            )}

            <form className="edit-room-form" onSubmit={handleSubmit}>
                <div className="form-group">
                    <label>{t(COPY.listing.what)}</label>
                    <select
                        name="propertyKind"
                        value={roomDetails.propertyKind}
                        onChange={(e) => {
                            const nextKind = e.target.value;
                            setRoomDetails((prev) => ({
                                ...prev,
                                propertyKind: nextKind,
                                roomType: nextKind === PROPERTY_KIND.HOUSE
                                    ? 'House'
                                    : (prev.roomType === 'House' ? '' : prev.roomType),
                                ...(nextKind === PROPERTY_KIND.HOUSE
                                    ? {
                                        minNights: prev.minNights || DEFAULT_HOUSE_STAY_RULES.minNights,
                                        checkInTime: prev.checkInTime || DEFAULT_HOUSE_STAY_RULES.checkInTime,
                                        checkOutTime: prev.checkOutTime || DEFAULT_HOUSE_STAY_RULES.checkOutTime,
                                        cancellationPolicy: prev.cancellationPolicy || DEFAULT_HOUSE_STAY_RULES.cancellationPolicy,
                                        securityDeposit: prev.securityDeposit || DEFAULT_HOUSE_STAY_RULES.securityDeposit
                                    }
                                    : {})
                            }));
                            setError('');
                        }}
                    >
                        {PROPERTY_KIND_OPTIONS.map((option) => (
                            <option key={option.value} value={option.value}>{t(option)}</option>
                        ))}
                    </select>
                </div>

                <div className="form-group">
                    <label>{isHouse ? t(COPY.listing.houseName) : t(COPY.listing.hotelName)}</label>
                    <input
                        type="text"
                        name="hotelName"
                        value={roomDetails.hotelName}
                        onChange={handleChange}
                        placeholder={isHouse ? t(COPY.listing.housePh) : t(COPY.listing.hotelName)}
                        required
                    />
                </div>

                {!isHouse && (
                    <div className="form-group">
                        <label>{t(COPY.search.roomType)}</label>
                        <select value={newRoomType ? 'new' : roomDetails.roomType} onChange={handleRoomTypeChange}>
                            <option value="">{t(COPY.listing.selectType)}</option>
                            {roomTypes.map((type) => (
                                <option key={type} value={type}>{type}</option>
                            ))}
                            <option value="new">{t(COPY.listing.otherType)}</option>
                        </select>
                        {(newRoomType || (roomDetails.roomType && !roomTypes.includes(roomDetails.roomType))) && (
                            <input
                                type="text"
                                name="roomType"
                                placeholder={t(COPY.listing.enterType)}
                                value={roomDetails.roomType}
                                onChange={handleChange}
                            />
                        )}
                    </div>
                )}

                <div className="form-group">
                    <label>{t(COPY.listing.size)}</label>
                    <select name="apartmentRooms" value={roomDetails.apartmentRooms} onChange={handleChange}>
                        {APARTMENT_ROOM_OPTIONS.map((option) => (
                            <option key={option.value} value={option.value}>{t(option)}</option>
                        ))}
                    </select>
                </div>

                {isHouse && (
                    <ListingStayRulesFields values={roomDetails} onChange={handleChange} />
                )}

                <div className="form-group">
                    <label>{t(COPY.listing.priceNight)}</label>
                    <input
                        type="number"
                        name="roomPrice"
                        min="0"
                        step="0.01"
                        value={roomDetails.roomPrice}
                        onChange={handleChange}
                        required
                    />
                </div>

                <div className="form-group">
                    <label>{t(COPY.listing.description)}</label>
                    <textarea
                        name="roomDescription"
                        value={roomDetails.roomDescription}
                        onChange={handleChange}
                        placeholder={t(COPY.listing.descPh)}
                    />
                </div>

                <div className="form-group">
                    <label>{t(COPY.common.address)}</label>
                    <input
                        type="text"
                        name="address"
                        value={roomDetails.address}
                        onChange={handleChange}
                        required
                    />
                    {isSearchingAddress && <p className="searching-message">{t(COPY.listing.lookingUp)}</p>}
                </div>

                <div className="form-group">
                    <label>{t(COPY.search.city)}</label>
                    <input
                        type="text"
                        name="city"
                        value={roomDetails.city}
                        onChange={handleChange}
                        required
                    />
                </div>

                <div className="form-group">
                    <label>{t(COPY.listing.maxAdults)}</label>
                    <input type="number" name="maxAdults" min="1" value={roomDetails.maxAdults} onChange={handleChange} />
                </div>
                <div className="form-group">
                    <label>{t(COPY.listing.maxChildren)}</label>
                    <input type="number" name="maxChildren" min="0" value={roomDetails.maxChildren} onChange={handleChange} />
                </div>

                <AmenityPicker value={amenities} onChange={setAmenities} />
                {isEdit && <p className="pending-hint">{t(COPY.amenities.moderationNote)}</p>}

                <div className="form-group">
                    <Map
                        position={mapCenter}
                        zoom={15}
                        onClick={handleMapClick}
                        title={roomDetails.address || t(COPY.listing.selected)}
                    />
                </div>

                {isEdit ? (
                    <EventProtectionToggle roomId={roomId} enabled={eventProtection} onChange={setEventProtection} />
                ) : (
                    <p className="pending-hint">🛡 {t(COPY.eventProtection.afterCreate)}</p>
                )}

                {isEdit && existingImages.length > 0 && (
                    <div className="form-group">
                        <label>{t(COPY.listing.photosNow)}</label>
                        <div className="photo-grid">
                            {existingImages.map((image, index) => (
                                <div key={image.id} className={`photo-chip ${image.isPrimary ? 'primary' : ''}`}>
                                    <img src={image.url} alt="" />
                                    <div className="photo-chip-actions">
                                        {!image.isPrimary && (
                                            <button type="button" onClick={() => handleSetPrimary(image.id)}>{t(COPY.listing.cover)}</button>
                                        )}
                                        <button type="button" onClick={() => moveImage(index, -1)} disabled={index === 0}>{t(COPY.listing.up)}</button>
                                        <button type="button" onClick={() => moveImage(index, 1)} disabled={index === existingImages.length - 1}>{t(COPY.listing.down)}</button>
                                        <button type="button" className="danger-btn" onClick={() => handleDeleteImage(image.id)}>{t(COPY.common.delete)}</button>
                                    </div>
                                </div>
                            ))}
                        </div>
                    </div>
                )}

                <div className="form-group">
                    <label>{isEdit ? t(COPY.listing.addPhotos) : t(COPY.listing.photos)}</label>
                    <input
                        type="file"
                        accept="image/jpeg,image/png,image/webp"
                        multiple
                        onChange={handleFileChange}
                        disabled={remainingSlots <= 0}
                    />
                </div>

                {photoFiles.length > 0 && (
                    <div className="photo-grid">
                        {photoFiles.map((file, index) => (
                            <div key={`${file.name}-${index}`} className={`photo-chip ${!isEdit && index === primaryIndex ? 'primary' : ''}`}>
                                <img src={URL.createObjectURL(file)} alt={file.name} />
                                <div className="photo-chip-actions">
                                    {!isEdit && (
                                        <button type="button" onClick={() => setPrimaryIndex(index)}>{t(COPY.listing.cover)}</button>
                                    )}
                                    <button type="button" className="danger-btn" onClick={() => removeDraftPhoto(index)}>{t(COPY.listing.remove)}</button>
                                </div>
                            </div>
                        ))}
                    </div>
                )}

                <button className="listing-form-submit" type="submit" disabled={saving}>
                    {saving ? t(COPY.listing.saving) : isEdit ? t(COPY.listing.saveListing) : t(COPY.listing.submit)}
                </button>
                {error && <p className="error-message">{error}</p>}
            </form>
        </div>
    );
};

export default LandlordListingFormPage;
