import { t } from './uiLocale';
import { COPY } from './uiCopy';
import { listingProductLabel } from './propertyKind';
import { apartmentRoomsLabel } from './apartmentRooms';

describe('ui locale dictionary', () => {
    test('picks hy ru en for the same key', () => {
        expect(t(COPY.nav.home, 'en')).toBe('Home');
        expect(t(COPY.nav.home, 'ru')).toBe('Главная');
        expect(t(COPY.nav.home, 'hy')).toBe('Գլխավոր');
    });

    test('falls back to english', () => {
        expect(t(COPY.home.tagline, 'xx')).toBe('Find a hotel room or a house in Armenia');
    });

    test('login is not the same word as check-in in Armenian', () => {
        expect(t(COPY.nav.login, 'hy')).toBe('Մուտք գործել');
        expect(t(COPY.search.checkIn, 'hy')).toBe('Մուտքի օր');
        expect(t(COPY.search.checkOut, 'hy')).toBe('Ելքի օր');
    });

    test('auth chrome has ru and hy', () => {
        expect(t(COPY.auth.signGuest, 'ru')).toBe('Войти как гость');
        expect(t(COPY.auth.signGuest, 'hy')).toBe('Մուտք որպես հյուր');
        expect(t(COPY.footer.contact, 'ru')).toBe('Контакты');
        expect(t(COPY.footer.contact, 'hy')).toBe('Կապ');
        expect(t(COPY.booking.viewBook, 'ru')).toContain('забронировать');
    });

    test('listing and size copy avoids calques', () => {
        expect(t(COPY.nav.listings, 'hy')).toBe('Իմ հայտարարությունները');
        expect(t(COPY.search.size, 'hy')).toBe('Սենյակների թիվ');
        expect(t(COPY.search.size, 'ru')).toBe('Квартирность');
        expect(t(COPY.search.found, 'hy', 3)).toBe('3 առաջարկ');
        expect(t(COPY.search.found, 'ru', 3)).toBe('3 варианта');
        expect(t(COPY.search.found, 'ru', 21)).toBe('21 вариант');
        expect(listingProductLabel({ propertyKind: 'HOUSE' }, 'hy')).toBe('Ամբողջ տուն');
        expect(listingProductLabel({ propertyKind: 'HOTEL' }, 'ru')).toBe('Номер в отеле');
        expect(apartmentRoomsLabel(1, 'hy')).toBe('1 սենյականոց');
        expect(apartmentRoomsLabel(2, 'ru')).toBe('2-комнатная');
    });
});
