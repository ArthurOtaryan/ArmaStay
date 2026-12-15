import { isHouseListing, listingProductLabel } from '../constants/propertyKind';

export function incomingGuestName(user) {
    if (!user) {
        return 'Guest';
    }
    const name = [user.firstName, user.lastName].filter(Boolean).join(' ').trim();
    return name || user.email || 'Guest';
}

export function incomingGuestPhone(user) {
    if (!user) {
        return '';
    }
    if (user.fullPhoneNumber) {
        return user.fullPhoneNumber;
    }
    return `${user.countryCode || ''}${user.phoneNumber || ''}`.trim();
}

export function incomingListingLabel(room, locale = 'en') {
    if (!room) {
        return 'Listing';
    }
    return [
        room.hotelName,
        listingProductLabel(room, locale),
        !isHouseListing(room) ? room.roomType : null
    ].filter(Boolean).join(' · ') || 'Listing';
}
