import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import PriceDropBanner from './PriceDropBanner';
import ApiService from '../../service/ApiService';
import { UiLocaleProvider } from '../../context/UiLocaleContext';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: { isAuthenticated: jest.fn(), isUser: jest.fn(), getFavorites: jest.fn() }
}));

const renderBanner = () => render(<UiLocaleProvider><MemoryRouter><PriceDropBanner /></MemoryRouter></UiLocaleProvider>);

beforeEach(() => {
    sessionStorage.clear();
    ApiService.isAuthenticated.mockReturnValue(true);
    ApiService.isUser.mockReturnValue(true);
});

test('counts saved places that became cheaper and can be hidden', async () => {
    ApiService.getFavorites.mockResolvedValue({ data: [
        { available: true, priceDrop: 15 },
        { available: true, priceDrop: null },
        { available: false, priceDrop: 30 },
        { available: true, priceDrop: 5 }
    ] });
    renderBanner();
    expect(await screen.findByText('2 places you saved are now cheaper')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'See prices' })).toHaveAttribute('href', '/profile#favorites');
    fireEvent.click(screen.getByRole('button', { name: 'Hide' }));
    expect(screen.queryByRole('status')).toBeNull();
});

test('asks nothing for a signed-out visitor', async () => {
    ApiService.isAuthenticated.mockReturnValue(false);
    renderBanner();
    await waitFor(() => expect(ApiService.getFavorites).not.toHaveBeenCalled());
    expect(screen.queryByRole('status')).toBeNull();
});

test('shows the biggest saving with its photo, new and old price', async () => {
    ApiService.getFavorites.mockResolvedValue({ data: [
        { available: true, priceDrop: 5, price: 40, title: 'Small Flat', city: 'Gyumri', photoUrl: 'a.jpg' },
        { available: true, priceDrop: 15, price: 47, title: 'Maple Yard Studio', city: 'Yerevan', photoUrl: 'b.jpg' }
    ] });
    renderBanner();
    expect(await screen.findByText(/Maple Yard Studio · Yerevan/)).toBeInTheDocument();
    expect(screen.getByText('and 1 more')).toBeInTheDocument();
    expect(screen.getByText('−15.00 USD')).toBeInTheDocument();
    expect(screen.getByText('47.00 USD/night')).toBeInTheDocument();
    expect(screen.getByText('62.00 USD')).toBeInTheDocument();
    expect(document.querySelector('.price-drop-photo img')).toHaveAttribute('src', 'b.jpg');
});
