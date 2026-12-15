import { PROPERTY_KIND } from '../constants/propertyKind';
import { catalogHref, mapPinKind, mapSearchQuery } from './mapCatalog';

describe('map catalog search', () => {
    test('map uses rooms/search query with catalog limit and kind', () => {
        expect(mapSearchQuery(PROPERTY_KIND.HOUSE)).toEqual({
            propertyKind: 'HOUSE',
            limit: 200
        });
        expect(mapSearchQuery(PROPERTY_KIND.HOTEL).propertyKind).toBe('HOTEL');
        expect(mapSearchQuery('').propertyKind).toBeUndefined();
        expect(mapSearchQuery('').limit).toBe(200);
    });

    test('hotel and house pins are different and catalog link keeps kind', () => {
        expect(mapPinKind({ propertyKind: 'HOTEL', roomType: 'Deluxe' })).toBe('hotel');
        expect(mapPinKind({ propertyKind: 'HOUSE', roomType: 'Deluxe' })).toBe('house');
        expect(catalogHref(PROPERTY_KIND.HOUSE)).toBe('/rooms?propertyKind=HOUSE');
        expect(catalogHref('')).toBe('/rooms');
    });
});
