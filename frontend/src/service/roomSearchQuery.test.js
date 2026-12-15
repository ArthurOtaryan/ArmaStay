import {
    accommodationToPropertyKind,
    buildRoomSearchQuery,
    propertyKindToAccommodation
} from './roomSearchQuery';

describe('roomSearchQuery', () => {
    test('Hotel/House maps to API propertyKind', () => {
        expect(accommodationToPropertyKind('hotels')).toBe('HOTEL');
        expect(accommodationToPropertyKind('homes')).toBe('HOUSE');
        expect(accommodationToPropertyKind('all')).toBe('');
        expect(propertyKindToAccommodation('HOUSE')).toBe('homes');
        expect(propertyKindToAccommodation('')).toBe('all');
    });

    test('house near Sevan search hits propertyKind not roomType', () => {
        const query = buildRoomSearchQuery({
            city: 'Sevan',
            propertyKind: 'HOUSE',
            guests: 2
        });

        expect(query.propertyKind).toBe('HOUSE');
        expect(query.city).toBe('Sevan');
        expect(query.minMaxAdults).toBe(2);
        expect(query.roomType).toBeUndefined();
        expect(query.limit).toBe(200);
    });

    test('All omits propertyKind so API returns both kinds', () => {
        const query = buildRoomSearchQuery({
            propertyKind: accommodationToPropertyKind('all'),
            apartmentRooms: 1
        });

        expect(query.propertyKind).toBeUndefined();
        expect(query.apartmentRooms).toBe(1);
    });

    test('lake house search sends stayTag LAKE', () => {
        const query = buildRoomSearchQuery({
            propertyKind: 'HOUSE',
            stayTag: 'LAKE'
        });
        expect(query.stayTag).toBe('LAKE');
        expect(query.propertyKind).toBe('HOUSE');
        expect(query.marz).toBeUndefined();
    });
});
