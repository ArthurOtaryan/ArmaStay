import ApiService from './ApiService';

jest.mock('axios', () => ({
    __esModule: true,
    default: {
        get: jest.fn(),
        post: jest.fn(),
        put: jest.fn(),
        delete: jest.fn()
    }
}));

describe('ApiService.handleError', () => {
    test('keeps API message so password reset can display it', () => {
        const error = {
            message: 'Request failed with status code 400',
            response: { status: 400, data: { message: 'User not found with email: a@b.c' } }
        };
        const wrapped = ApiService.handleError(error);
        expect(wrapped).toBeInstanceOf(Error);
        expect(wrapped.message).toBe('User not found with email: a@b.c');
        expect(wrapped.response.data.message).toBe('User not found with email: a@b.c');
    });
});

describe('ApiService.getHeader', () => {
    afterEach(() => {
        window.localStorage.clear();
    });

    test('never puts a token in headers: the session is the httpOnly cookie', () => {
        window.localStorage.setItem('token', 'abc');
        expect(ApiService.getHeader()).toEqual({
            'X-Requested-With': 'ArmaStay',
            'Content-Type': 'application/json'
        });
    });
});

describe('ApiService.resolveBaseUrl', () => {
    test('defaults to local backend and strips a trailing slash', () => {
        expect(ApiService.resolveBaseUrl(undefined)).toBe('http://localhost:4040');
        expect(ApiService.resolveBaseUrl('http://api.example.com/')).toBe('http://api.example.com');
    });
});
