import { incomingGuestName, incomingGuestPhone, incomingListingLabel } from './incomingBookings';

describe('incoming bookings labels', () => {
    test('uses guest full name when present', () => {
        expect(incomingGuestName({ firstName: 'Anna', lastName: 'Guest', email: 'a@x.com' })).toBe('Anna Guest');
    });

    test('falls back to email then Guest', () => {
        expect(incomingGuestName({ email: 'a@x.com' })).toBe('a@x.com');
        expect(incomingGuestName(null)).toBe('Guest');
    });

    test('prefers full phone number', () => {
        expect(incomingGuestPhone({
            fullPhoneNumber: '+37411111111',
            countryCode: '+374',
            phoneNumber: '11111111'
        })).toBe('+37411111111');
        expect(incomingGuestPhone({ countryCode: '+374', phoneNumber: '11111111' })).toBe('+37411111111');
        expect(incomingGuestPhone(null)).toBe('');
    });

    test('labels hotel and house listings', () => {
        expect(incomingListingLabel({
            hotelName: 'Yerevan Hotel',
            propertyKind: 'HOTEL',
            roomType: 'Deluxe'
        })).toBe('Yerevan Hotel · Hotel room · Deluxe');
        expect(incomingListingLabel({
            hotelName: 'Sevan House',
            propertyKind: 'HOUSE',
            roomType: 'House'
        })).toBe('Sevan House · Entire house');
        expect(incomingListingLabel(null)).toBe('Listing');
    });
});
