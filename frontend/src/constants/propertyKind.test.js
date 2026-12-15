import {
    listingProductLabel,
    listingStayTitle,
    appendListingKindFields,
    PROPERTY_KIND
} from './propertyKind';

describe('listing product labels', () => {
    test('cards show Hotel room vs Entire house not a kind badge only', () => {
        expect(listingProductLabel({ propertyKind: 'HOTEL', roomType: 'Deluxe' })).toBe('Hotel room');
        expect(listingProductLabel({ propertyKind: 'HOUSE', roomType: 'Deluxe' })).toBe('Entire house');
        expect(listingProductLabel({ propertyKind: 'HOUSE', roomType: 'House' })).toBe('Entire house');
    });

    test('hotel card title is Hotel · room type', () => {
        expect(listingStayTitle({ propertyKind: 'HOTEL', hotelName: 'Cascade Plaza Hotel', roomType: 'Deluxe' }))
            .toBe('Cascade Plaza Hotel · Deluxe');
        expect(listingStayTitle({ propertyKind: 'HOUSE', hotelName: 'Sevan Lakeside House' }))
            .toBe('Sevan Lakeside House');
    });

    test('house form sends House roomType and P10 stay rules', () => {
        const formData = new FormData();
        appendListingKindFields(formData, {
            propertyKind: PROPERTY_KIND.HOUSE,
            roomType: 'Deluxe',
            minNights: 4,
            checkInTime: '16:00',
            checkOutTime: '10:00',
            cancellationPolicy: 'STRICT',
            securityDeposit: '75'
        });
        expect(formData.get('propertyKind')).toBe('HOUSE');
        expect(formData.get('roomType')).toBe('House');
        expect(formData.get('minNights')).toBe('4');
        expect(formData.get('checkInTime')).toBe('16:00');
        expect(formData.get('cancellationPolicy')).toBe('STRICT');
        expect(formData.get('securityDeposit')).toBe('75');
    });

    test('hotel form sends room type and skips stay rules', () => {
        const formData = new FormData();
        appendListingKindFields(formData, {
            propertyKind: PROPERTY_KIND.HOTEL,
            roomType: 'Deluxe',
            minNights: 4
        });
        expect(formData.get('propertyKind')).toBe('HOTEL');
        expect(formData.get('roomType')).toBe('Deluxe');
        expect(formData.get('minNights')).toBeNull();
    });
});
