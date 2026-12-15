import ApiService from './ApiService';

jest.mock('axios', () => ({ post: jest.fn(), get: jest.fn(), interceptors: { response: { use: jest.fn() } } }));

const tokenWithExp = (expSeconds) => {
    const payload = btoa(JSON.stringify({ sub: 'guest@example.com', exp: expSeconds }))
        .replace(/\+/g, '-')
        .replace(/\//g, '_')
        .replace(/=+$/, '');
    return `header.${payload}.signature`;
};

describe('ApiService session', () => {
    afterEach(() => localStorage.clear());

    it('treats a token past its exp as expired', () => {
        const now = Date.UTC(2026, 10, 3);
        expect(ApiService.isTokenExpired(tokenWithExp(now / 1000 - 1), now)).toBe(true);
        expect(ApiService.isTokenExpired(tokenWithExp(now / 1000 + 3600), now)).toBe(false);
    });

    it('leaves an unreadable token for the server to judge', () => {
        expect(ApiService.isTokenExpired('not-a-jwt')).toBe(false);
    });

    it('remembers role and end time but never the token', () => {
        ApiService.rememberSession({ role: 'USER', token: tokenWithExp(Math.floor(Date.now() / 1000) + 3600) });

        expect(localStorage.getItem('token')).toBeNull();
        expect(localStorage.getItem('role')).toBe('USER');
        expect(ApiService.isAuthenticated()).toBe(true);
    });

    it('logs out locally when the session has ended', () => {
        ApiService.rememberSession({ role: 'USER', token: tokenWithExp(Math.floor(Date.now() / 1000) - 60) });

        expect(ApiService.isAuthenticated()).toBe(false);
        expect(localStorage.getItem('role')).toBeNull();
        expect(localStorage.getItem('sessionExpiresAt')).toBeNull();
    });

    it('drops a token stored by an older version', () => {
        localStorage.setItem('token', tokenWithExp(Math.floor(Date.now() / 1000) + 3600));
        localStorage.setItem('role', 'USER');

        expect(ApiService.isAuthenticated()).toBe(false);
        expect(localStorage.getItem('token')).toBeNull();
    });
});
