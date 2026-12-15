import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { render, screen } from '@testing-library/react';
import { AdminRoute, PaymentRoute, ProtectedRoute } from './guard';
import ApiService from './ApiService';

jest.mock('./ApiService', () => ({
    __esModule: true,
    default: {
        isAuthenticated: jest.fn(),
        isAdmin: jest.fn(),
        isLandlord: jest.fn()
    }
}));

const renderAt = (path, element) => render(
    <MemoryRouter initialEntries={[path]}>
        <Routes>
            <Route path="/login" element={<div>login-page</div>} />
            <Route path="/landlord" element={<div>landlord-home</div>} />
            <Route path="/home" element={<div>home-page</div>} />
            <Route path="/admin" element={<AdminRoute element={<div>admin-secret</div>} />} />
            <Route path="/payment" element={<PaymentRoute element={<div>payment-page</div>} />} />
            <Route path="/profile" element={<ProtectedRoute element={<div>profile-page</div>} />} />
        </Routes>
    </MemoryRouter>
);

describe('route guards', () => {
    afterEach(() => {
        jest.clearAllMocks();
    });

    test('PaymentRoute sends guests without a token to login', () => {
        ApiService.isAuthenticated.mockReturnValue(false);
        ApiService.isLandlord.mockReturnValue(false);
        renderAt('/payment');
        expect(screen.getByText('login-page')).toBeInTheDocument();
        expect(screen.queryByText('payment-page')).not.toBeInTheDocument();
    });

    test('PaymentRoute blocks host accounts', () => {
        ApiService.isAuthenticated.mockReturnValue(true);
        ApiService.isLandlord.mockReturnValue(true);
        renderAt('/payment');
        expect(screen.getByText('landlord-home')).toBeInTheDocument();
        expect(screen.queryByText('payment-page')).not.toBeInTheDocument();
    });

    test('PaymentRoute allows authenticated guests', () => {
        ApiService.isAuthenticated.mockReturnValue(true);
        ApiService.isLandlord.mockReturnValue(false);
        renderAt('/payment');
        expect(screen.getByText('payment-page')).toBeInTheDocument();
    });

    test('ProtectedRoute sends anonymous users to login', () => {
        ApiService.isAuthenticated.mockReturnValue(false);
        renderAt('/profile');
        expect(screen.getByText('login-page')).toBeInTheDocument();
    });

    test('AdminRoute rejects non-admins', () => {
        ApiService.isAdmin.mockReturnValue(false);
        renderAt('/admin');
        expect(screen.getByText('login-page')).toBeInTheDocument();
        expect(screen.queryByText('admin-secret')).not.toBeInTheDocument();
    });
});
