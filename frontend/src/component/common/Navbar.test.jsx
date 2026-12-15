import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import Navbar from './Navbar';
import { UiLocaleProvider } from '../../context/UiLocaleContext';
import { UI_LOCALE_KEY } from '../../constants/uiLocale';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: {
        isAuthenticated: () => false,
        isAdmin: () => false,
        isUser: () => false,
        isLandlord: () => false
    }
}));

jest.mock('../../service/checkoutHold', () => ({
    releasePendingCheckout: jest.fn()
}));

const renderNav = () => render(
    <UiLocaleProvider>
        <MemoryRouter>
            <Navbar />
        </MemoryRouter>
    </UiLocaleProvider>
);

describe('navbar language switch', () => {
    afterEach(() => {
        window.localStorage.removeItem(UI_LOCALE_KEY);
    });

    test('marks the current route with the active class', () => {
        render(
            <UiLocaleProvider>
                <MemoryRouter initialEntries={['/rooms']}>
                    <Navbar />
                </MemoryRouter>
            </UiLocaleProvider>
        );
        expect(screen.getAllByRole('link', { name: 'Search' }).some((link) => link.classList.contains('active'))).toBe(true);
        expect(screen.getAllByRole('link', { name: 'Home' }).every((link) => !link.classList.contains('active'))).toBe(true);
    });

    test('switches chrome from English to Russian and Armenian', () => {
        renderNav();
        expect(screen.getAllByRole('link', { name: 'Home' }).length).toBeGreaterThan(0);
        fireEvent.click(screen.getByRole('button', { name: 'RU' }));
        expect(screen.getAllByRole('link', { name: 'Главная' }).length).toBeGreaterThan(0);
        fireEvent.click(screen.getByRole('button', { name: 'HY' }));
        expect(screen.getAllByRole('link', { name: 'Գլխավոր' }).length).toBeGreaterThan(0);
    });
});
