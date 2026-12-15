export const CATALOG_SEARCH_LIMIT = 200;
export const HOME_TOP_LIMIT = 3;

export function accommodationToPropertyKind(accommodationType) {
    if (accommodationType === 'hotels') {
        return 'HOTEL';
    }
    if (accommodationType === 'homes') {
        return 'HOUSE';
    }
    return '';
}

export function propertyKindToAccommodation(propertyKind) {
    const kind = String(propertyKind || '').toUpperCase();
    if (kind === 'HOTEL') {
        return 'hotels';
    }
    if (kind === 'HOUSE') {
        return 'homes';
    }
    return 'all';
}

/** Sort options of the search page; '' keeps the server's default order. */
export const ROOM_SORTS = {
    checked: { sortBy: 'GUEST_CHECKED' },
    price: { sortBy: 'ROOM_PRICE', sortDirection: 'ASC' },
    rating: { sortBy: 'AVG_RATING', sortDirection: 'DESC' }
};

export function buildRoomSearchQuery({
    city,
    checkIn,
    checkOut,
    guests,
    propertyKind,
    apartmentRooms,
    roomType,
    minPrice,
    maxPrice,
    minChildren,
    minRating,
    marz,
    stayTag,
    eventProtection,
    amenities,
    limit = CATALOG_SEARCH_LIMIT,
    page,
    sortBy,
    sortDirection
} = {}) {
    const params = {};

    if (city) {
        params.city = city;
    }
    if (checkIn && checkOut) {
        params.checkInDate = checkIn;
        params.checkOutDate = checkOut;
    }
    if (guests !== undefined && guests !== null && guests !== '') {
        params.minMaxAdults = Number(guests);
    }

    const kind = String(propertyKind || '').toUpperCase();
    if (kind === 'HOTEL' || kind === 'HOUSE') {
        params.propertyKind = kind;
    }

    if (apartmentRooms !== undefined && apartmentRooms !== null && apartmentRooms !== '') {
        params.apartmentRooms = Number(apartmentRooms);
    }
    if (roomType) {
        params.roomType = roomType;
    }
    if (minPrice !== undefined && minPrice !== null && minPrice !== '') {
        params.minRoomPrice = minPrice;
    }
    if (maxPrice !== undefined && maxPrice !== null && maxPrice !== '') {
        params.maxRoomPrice = maxPrice;
    }
    if (minChildren !== undefined && minChildren !== null && minChildren !== '') {
        params.minMaxChildren = Number(minChildren);
    }
    if (minRating && Number(minRating) > 0) {
        params.minAvgRating = Number(minRating);
    }
    if (eventProtection) {
        params.eventProtection = true;
    }
    // AMN-4: "WIFI,PARKING" or ['WIFI', 'PARKING']; the server combines them with AND.
    const amenityCodes = (Array.isArray(amenities) ? amenities : String(amenities || '').split(','))
        .map((code) => String(code).trim())
        .filter(Boolean);
    if (amenityCodes.length > 0) {
        params.amenities = amenityCodes.join(',');
    }
    if (marz) {
        params.marz = marz;
    }
    if (stayTag) {
        params.stayTag = stayTag;
    }
    if (limit) {
        params.limit = limit;
    }
    if (page !== undefined && page !== null && page !== '') {
        params.page = page;
    }
    if (sortBy) {
        params.sortBy = sortBy;
    }
    if (sortDirection) {
        params.sortDirection = sortDirection;
    }

    return params;
}
