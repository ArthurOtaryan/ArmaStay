import { clearFavoriteIntent, FAVORITE_INTENT_TTL_MS, rememberFavoriteIntent, takeFavoriteIntent } from './favoriteIntent';

describe('save after signing in', () => {
    beforeEach(() => window.sessionStorage.clear());
    afterEach(() => jest.restoreAllMocks());

    test('is used once', () => {
        rememberFavoriteIntent(7, '/rooms?city=Sevan');
        expect(takeFavoriteIntent()).toEqual({ roomId: 7, path: '/rooms?city=Sevan' });
        expect(takeFavoriteIntent()).toBeNull();
    });

    test('expires and can be cleared', () => {
        const now = Date.now();
        rememberFavoriteIntent(7, '/rooms');
        jest.spyOn(Date, 'now').mockReturnValue(now + FAVORITE_INTENT_TTL_MS + 60000);
        expect(takeFavoriteIntent()).toBeNull();
        jest.restoreAllMocks();
        rememberFavoriteIntent(7, '/rooms');
        clearFavoriteIntent();
        expect(takeFavoriteIntent()).toBeNull();
    });

    test('damaged data and foreign addresses are not trusted', () => {
        window.sessionStorage.setItem('favoriteIntent', 'not json');
        expect(takeFavoriteIntent()).toBeNull();
        rememberFavoriteIntent('7; drop', '/rooms');
        expect(takeFavoriteIntent()).toBeNull();
        ['//evil.example', 'https://evil.example', '/\\\\evil.example', undefined].forEach((path) => {
            rememberFavoriteIntent(7, path);
            expect(takeFavoriteIntent()).toEqual({ roomId: 7, path: null });
        });
    });
});
