import {
    detailText,
    matchesQuery,
    roomAmenitySummary,
    selectionFromRoom,
    serializeSelection
} from './amenityCatalog';
import { AMENITY_CATALOG } from './amenityCatalog.fixture';

jest.mock('./ApiService', () => ({ __esModule: true, default: { getAmenityCatalog: jest.fn() } }));

describe('amenity catalog helpers (AMN)', () => {
    test('selection is sent in catalog order, details after a colon', () => {
        expect(serializeSelection({ PARKING: 'FREE', WIFI: '100', TONIR: '' }, AMENITY_CATALOG)).toBe('WIFI:100,PARKING:FREE,TONIR');
        expect(serializeSelection({}, AMENITY_CATALOG)).toBe('');
    });

    test('a room from the API becomes a selection and back', () => {
        const room = { amenities: [{ code: 'WIFI', detail: '50' }, { code: 'BALCONY' }] };
        expect(selectionFromRoom(room)).toEqual({ WIFI: '50', BALCONY: '' });
        expect(selectionFromRoom({})).toEqual({});
    });

    test('details read as text in the interface language', () => {
        expect(detailText(AMENITY_CATALOG.byCode.WIFI, '100', 'ru')).toBe('100 Мбит/с');
        expect(detailText(AMENITY_CATALOG.byCode.PARKING, 'PAID', 'hy')).toBe('վճարովի');
        expect(detailText(AMENITY_CATALOG.byCode.BALCONY, '', 'en')).toBe('');
    });

    test('search matches labels in every language and the code', () => {
        expect(matchesQuery(AMENITY_CATALOG.byCode.PARKING, 'парк')).toBe(true);
        expect(matchesQuery(AMENITY_CATALOG.byCode.PARKING, 'կայան')).toBe(true);
        expect(matchesQuery(AMENITY_CATALOG.byCode.PARKING, 'wifi')).toBe(false);
        expect(matchesQuery(AMENITY_CATALOG.byCode.WIFI, '')).toBe(true);
    });

    test('room summary: top by popularity, groups by category, absence only for key amenities', () => {
        const summary = roomAmenitySummary(AMENITY_CATALOG, [
            { code: 'TONIR' }, { code: 'BALCONY' }, { code: 'WIFI', detail: '100' }, { code: 'PARKING', detail: 'FREE' },
            { code: 'MOUNTAIN_VIEW' }, { code: 'BBQ_GRILL' }, { code: 'BACKUP_POWER' }, { code: 'UNKNOWN' }
        ], 6);
        expect(summary.total).toBe(7);
        expect(summary.top.map((amenity) => amenity.code)).toEqual(['WIFI', 'PARKING', 'BALCONY', 'BBQ_GRILL', 'MOUNTAIN_VIEW', 'BACKUP_POWER']);
        expect(summary.groups.map((group) => group.category.code)).toEqual(['BASICS', 'OUTDOOR', 'LOCAL']);
        expect(summary.missingKey.map((amenity) => amenity.code)).toEqual(['AIR_CONDITIONING', 'HEATING']);
    });
});
