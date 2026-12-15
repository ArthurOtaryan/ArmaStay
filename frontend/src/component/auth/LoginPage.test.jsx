import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import LoginPage from './LoginPage';
import ApiService from '../../service/ApiService';
import { FAVORITE_NOTICE_EVENT, rememberFavoriteIntent, takeFavoriteIntent } from '../../service/favoriteIntent';
import { UiLocaleProvider } from '../../context/UiLocaleContext';

const mockNavigate = jest.fn();

jest.mock('react-router-dom', () => {
    const actual = jest.requireActual('react-router-dom');
    return {
        ...actual,
        useNavigate: () => mockNavigate
    };
});

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: {
        loginUser: jest.fn(),
        addFavorite: jest.fn(),
        homePathForRole: jest.fn(() => '/home')
    }
}));

const renderLogin = () => render(
    <UiLocaleProvider>
        <MemoryRouter>
            <LoginPage />
        </MemoryRouter>
    </UiLocaleProvider>
);

describe('LoginPage', () => {
    afterEach(() => {
        jest.clearAllMocks();
        window.localStorage.clear();
        window.sessionStorage.clear();
    });

    const signIn = (buttonName) => {
        fireEvent.change(screen.getByPlaceholderText(/email/i), { target: { value: 'guest@example.com' } });
        fireEvent.change(screen.getByPlaceholderText(/password/i), { target: { value: 'secret' } });
        fireEvent.click(screen.getByRole('button', { name: buttonName }));
    };

    const listenForNotices = () => {
        const notices = [];
        const listener = (event) => notices.push(event.detail.saved);
        window.addEventListener(FAVORITE_NOTICE_EVENT, listener);
        return { notices, stop: () => window.removeEventListener(FAVORITE_NOTICE_EVENT, listener) };
    };

    test('the place a visitor tapped is saved right after signing in, once, and the guest goes back to it', async () => {
        ApiService.loginUser.mockResolvedValue({ statusCode: 200, token: 'jwt-1', role: 'USER' });
        ApiService.addFavorite.mockResolvedValue({});
        rememberFavoriteIntent(5, '/room-details-book/5');
        const { notices, stop } = listenForNotices();
        renderLogin();
        signIn(/sign in as guest/i);

        await waitFor(() => expect(mockNavigate).toHaveBeenCalledWith('/room-details-book/5', { replace: true }));
        expect(ApiService.addFavorite).toHaveBeenCalledTimes(1);
        expect(ApiService.addFavorite).toHaveBeenCalledWith(5);
        expect(notices).toEqual([true]);
        expect(takeFavoriteIntent()).toBeNull();
        stop();
    });

    test('a failed save does not stop the sign-in and is announced', async () => {
        ApiService.loginUser.mockResolvedValue({ statusCode: 200, token: 'jwt-1', role: 'USER' });
        ApiService.addFavorite.mockRejectedValue({ response: { status: 404 } });
        rememberFavoriteIntent(5, '/rooms');
        const { notices, stop } = listenForNotices();
        renderLogin();
        signIn(/sign in as guest/i);
        await waitFor(() => expect(mockNavigate).toHaveBeenCalledWith('/rooms', { replace: true }));
        expect(notices).toEqual([false]);
        stop();
    });

    test('a host who signs in does not save it, and the intent is gone', async () => {
        ApiService.loginUser.mockResolvedValue({ statusCode: 200, token: 'jwt-2', role: 'LANDLORD' });
        ApiService.homePathForRole.mockReturnValue('/landlord');
        rememberFavoriteIntent(5, '/rooms');
        renderLogin();
        signIn(/sign in as guest/i);
        await waitFor(() => expect(mockNavigate).toHaveBeenCalledWith('/landlord', { replace: true }));
        expect(ApiService.addFavorite).not.toHaveBeenCalled();
        expect(takeFavoriteIntent()).toBeNull();
    });

    test('keeps no token in page storage and navigates after a successful guest login', async () => {
        ApiService.loginUser.mockResolvedValue({ statusCode: 200, token: 'jwt-1', role: 'USER' });
        ApiService.homePathForRole.mockReturnValue('/home');
        renderLogin();

        fireEvent.change(screen.getByPlaceholderText(/email/i), { target: { value: 'guest@example.com' } });
        fireEvent.change(screen.getByPlaceholderText(/password/i), { target: { value: 'secret' } });
        fireEvent.click(screen.getByRole('button', { name: /sign in as guest/i }));

        await waitFor(() => {
            expect(ApiService.loginUser).toHaveBeenCalledWith({
                email: 'guest@example.com',
                password: 'secret',
                loginAs: 'USER'
            });
            expect(window.localStorage.getItem('token')).toBeNull();
            expect(mockNavigate).toHaveBeenCalledWith('/home', { replace: true });
        });
    });
});
