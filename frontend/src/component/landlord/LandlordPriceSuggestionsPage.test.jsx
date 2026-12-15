import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import LandlordPriceSuggestionsPage from './LandlordPriceSuggestionsPage';
import ApiService from '../../service/ApiService';
import { UiLocaleProvider } from '../../context/UiLocaleContext';
import { quoteStay } from '../../service/stayPrice';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: {
        getPriceSuggestions: jest.fn(),
        decidePriceSuggestion: jest.fn(),
        acceptAllPriceSuggestions: jest.fn()
    }
}));

jest.mock('../../context/FxRatesContext', () => ({
    useMoney: () => ({ formatMoney: (value) => `$${value}` })
}));

const suggestion = (id, date, status = 'SUGGESTED') => ({
    id,
    stayDate: date,
    basePrice: 100,
    suggestedPrice: 125,
    percent: 25,
    reasonText: '+25%: Rock Night, 2026-11-28, 1.2 km from the listing. Source: https://tkt.am/e/1',
    status
});

const renderPage = () => render(
    <UiLocaleProvider>
        <MemoryRouter initialEntries={['/landlord/listings/9/prices']}>
            <Routes>
                <Route path="/landlord/listings/:roomId/prices" element={<LandlordPriceSuggestionsPage />} />
            </Routes>
        </MemoryRouter>
    </UiLocaleProvider>
);

describe('host price suggestions', () => {
    beforeEach(() => jest.clearAllMocks());

    test('shows old and new price with the reason, and the host accepts one night', async () => {
        ApiService.getPriceSuggestions.mockResolvedValue({ data: [suggestion(1, '2026-11-27'), suggestion(2, '2026-11-28')] });
        ApiService.decidePriceSuggestion.mockResolvedValue({ statusCode: 200 });
        renderPage();

        expect(await screen.findByText(/Night: 2026-11-27/)).toBeInTheDocument();
        expect(ApiService.getPriceSuggestions).toHaveBeenCalledWith('9', 'en');
        expect(screen.getAllByText('$125')).toHaveLength(2);
        expect(screen.getAllByText(/Rock Night, 2026-11-28, 1.2 km/)).toHaveLength(2);

        fireEvent.click(screen.getAllByRole('button', { name: 'Accept' })[0]);
        await waitFor(() => expect(ApiService.decidePriceSuggestion).toHaveBeenCalledWith('9', 1, 'accept'));
        expect(screen.getByRole('button', { name: /Accept all suggestions/ })).toBeInTheDocument();
    });

    test('decided nights have no buttons', async () => {
        ApiService.getPriceSuggestions.mockResolvedValue({ data: [suggestion(3, '2026-11-28', 'ACCEPTED')] });
        renderPage();

        expect(await screen.findByText('Accepted')).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: 'Accept' })).not.toBeInTheDocument();
    });
});

describe('stay quote with per-night prices', () => {
    const start = new Date(2026, 10, 27);
    const end = new Date(2026, 10, 30);

    test('without event prices the total is the same as before', () => {
        expect(quoteStay({ nightlyPrice: 100, startDate: start, endDate: end, totalGuests: 2, nightlyPrices: [100, 100, 100] }))
            .toEqual(quoteStay({ nightlyPrice: 100, startDate: start, endDate: end, totalGuests: 2 }));
    });

    test('an accepted event night and the group discount', () => {
        const quote = quoteStay({ nightlyPrice: 100, startDate: start, endDate: end, totalGuests: 4, nightlyPrices: [100, 125, 100] });

        expect(quote.subtotal).toBe(325);
        expect(quote.discount).toBeCloseTo(16.25);
        expect(quote.total).toBeCloseTo(308.75);
    });

    test('a list that does not match the nights falls back to the base price', () => {
        expect(quoteStay({ nightlyPrice: 100, startDate: start, endDate: end, totalGuests: 1, nightlyPrices: [125] }).subtotal).toBe(300);
    });
});
