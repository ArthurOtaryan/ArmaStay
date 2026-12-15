import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import FavoriteButton from './FavoriteButton';
import ApiService from '../../service/ApiService';
import { takeFavoriteIntent } from '../../service/favoriteIntent';
import { UiLocaleProvider } from '../../context/UiLocaleContext';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: {
        isAdmin: jest.fn(), isLandlord: jest.fn(), isAuthenticated: jest.fn(), addFavorite: jest.fn(), removeFavorite: jest.fn()
    }
}));

const LoginProbe = () => {
    const location = useLocation();
    return <p>login from {location.state?.from?.pathname}{location.state?.from?.search}</p>;
};

const renderHeart = (room) => render(
    <UiLocaleProvider>
        <MemoryRouter initialEntries={['/rooms?city=Yerevan']}>
            <Routes>
                <Route path="/rooms" element={<FavoriteButton room={room} />} />
                <Route path="/login" element={<LoginProbe />} />
            </Routes>
        </MemoryRouter>
    </UiLocaleProvider>
);

const add = () => screen.getByRole('button', { name: 'Save to favorites' });
const remove = () => screen.getByRole('button', { name: 'Remove from favorites' });
const deferred = () => {
    const result = {};
    result.promise = new Promise((resolve, reject) => Object.assign(result, { resolve, reject }));
    return result;
};

describe('favorite heart', () => {
    beforeEach(() => {
        jest.resetAllMocks();
        window.sessionStorage.clear();
        window.localStorage.clear();
        ApiService.isAdmin.mockReturnValue(false);
        ApiService.isLandlord.mockReturnValue(false);
        ApiService.isAuthenticated.mockReturnValue(true);
        ApiService.addFavorite.mockResolvedValue({});
        ApiService.removeFavorite.mockResolvedValue({});
    });

    test('turns red at once, before the server answers, and back on the second click', async () => {
        const request = deferred();
        ApiService.addFavorite.mockReturnValue(request.promise);
        renderHeart({ id: 5, isFavorite: false });
        expect(add()).toHaveAttribute('aria-pressed', 'false');
        fireEvent.click(add());
        expect(remove()).toHaveAttribute('aria-pressed', 'true');
        expect(remove()).toHaveClass('is-saved');
        await act(async () => request.resolve({}));

        fireEvent.click(remove());
        expect(add()).toBeInTheDocument();
        await waitFor(() => expect(ApiService.removeFavorite).toHaveBeenCalledWith(5));
    });

    test('goes back and says so when the server refuses', async () => {
        ApiService.addFavorite.mockRejectedValue({ response: { status: 500 } });
        renderHeart({ id: 5, isFavorite: false });
        fireEvent.click(add());
        expect(remove()).toBeInTheDocument();
        expect(await screen.findByRole('alert')).toHaveTextContent('Not saved. Please try again.');
        expect(add()).toHaveAttribute('aria-pressed', 'false');
    });

    test('a failed removal keeps the heart red', async () => {
        ApiService.removeFavorite.mockRejectedValue(new Error('offline'));
        renderHeart({ id: 5, isFavorite: true });
        fireEvent.click(remove());
        expect(await screen.findByRole('alert')).toBeInTheDocument();
        expect(remove()).toHaveClass('is-saved');
    });

    test('clicks made during a request are not lost: only the last choice is sent', async () => {
        const request = deferred();
        ApiService.addFavorite.mockReturnValueOnce(request.promise);
        renderHeart({ id: 5, isFavorite: false });
        fireEvent.click(add());
        fireEvent.click(remove());
        expect(ApiService.removeFavorite).not.toHaveBeenCalled();
        await act(async () => request.resolve({}));
        await waitFor(() => expect(ApiService.removeFavorite).toHaveBeenCalledTimes(1));
        expect(ApiService.addFavorite).toHaveBeenCalledTimes(1);
        expect(add()).toBeInTheDocument();
    });

    test('a visitor is asked to sign in; the place and the page are remembered', () => {
        ApiService.isAuthenticated.mockReturnValue(false);
        renderHeart({ id: 5, isFavorite: false });
        fireEvent.click(add());
        expect(ApiService.addFavorite).not.toHaveBeenCalled();
        expect(screen.getByRole('dialog', { name: 'Sign in to save this place' })).toBeInTheDocument();
        expect(add()).toHaveAttribute('aria-pressed', 'false');

        fireEvent.click(screen.getByRole('button', { name: 'Not now' }));
        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
        expect(takeFavoriteIntent()).toBeNull();

        fireEvent.click(add());
        fireEvent.click(screen.getByRole('button', { name: 'Sign in' }));
        expect(screen.getByText('login from /rooms?city=Yerevan')).toBeInTheDocument();
        expect(takeFavoriteIntent()).toEqual({ roomId: 5, path: '/rooms?city=Yerevan' });
    });

    test('an expired session asks to sign in instead of a general error', async () => {
        ApiService.addFavorite.mockRejectedValue({ response: { status: 401 } });
        renderHeart({ id: 5, isFavorite: false });
        fireEvent.click(add());
        expect(await screen.findByRole('dialog')).toBeInTheDocument();
        expect(add()).toBeInTheDocument();
    });

    test('is hidden when favorites are off and for hosts and admins', () => {
        const { unmount } = renderHeart({ id: 5 });
        expect(screen.queryByRole('button')).not.toBeInTheDocument();
        unmount();
        ApiService.isLandlord.mockReturnValue(true);
        const host = renderHeart({ id: 5, isFavorite: false });
        expect(screen.queryByRole('button')).not.toBeInTheDocument();
        host.unmount();
        ApiService.isLandlord.mockReturnValue(false);
        ApiService.isAdmin.mockReturnValue(true);
        renderHeart({ id: 5, isFavorite: false });
        expect(screen.queryByRole('button')).not.toBeInTheDocument();
    });
});
