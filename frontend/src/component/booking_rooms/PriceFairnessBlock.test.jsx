import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import PriceFairnessBlock from './PriceFairnessBlock';
import ApiService from '../../service/ApiService';
import { UiLocaleProvider } from '../../context/UiLocaleContext';
import { UI_LOCALE_KEY } from '../../constants/uiLocale';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: {
        getPriceFairness: jest.fn()
    }
}));

jest.mock('../../context/FxRatesContext', () => ({
    useMoney: () => ({ formatMoney: (value) => `$${value}`, formatMoneyPerNight: (value) => `$${value} / night` })
}));

const IN = new Date(2026, 11, 10);
const OUT = new Date(2026, 11, 12);

const answer = (overrides) => ({
    data: {
        color: 'GREEN', enoughData: true, deviation: 0, market: { median: 100, comparables: 5, scope: 'CITY', gap: 0.02 },
        reasons: [], cheaperDates: [], cheaperListings: [], note: null, ...overrides
    }
});

const renderBlock = (props = {}, locale = 'en') => {
    window.localStorage.setItem(UI_LOCALE_KEY, locale);
    return render(
        <UiLocaleProvider>
            <MemoryRouter>
                <PriceFairnessBlock roomId="9" checkInDate={IN} checkOutDate={OUT} adults={2} {...props} />
            </MemoryRouter>
        </UiLocaleProvider>
    );
};

describe('price traffic light on the listing page', () => {
    beforeEach(() => jest.clearAllMocks());
    afterEach(() => window.localStorage.clear());

    test('green: usual price, with the share cheaper than similar listings', async () => {
        ApiService.getPriceFairness.mockResolvedValue(answer({ market: { median: 100, comparables: 5, scope: 'CITY', gap: -0.2 } }));
        renderBlock();
        expect(await screen.findByText('Usual price · 20% cheaper than similar listings')).toBeInTheDocument();
        expect(ApiService.getPriceFairness).toHaveBeenCalledWith('9', '2026-12-10', '2026-12-12', 2, 'en');
        expect(screen.getByText(/in line with this listing's usual price/)).toBeInTheDocument();
    });

    test('yellow: reason text and the event source link', async () => {
        ApiService.getPriceFairness.mockResolvedValue(answer({
            color: 'YELLOW', deviation: 0.25,
            reasons: [{ code: 'EVENT_DEMAND', text: '+25% over the usual price: "Rock Night", 10.12, 1.8 km away.',
                details: { sourceUrl: 'https://tkt.am/e/7', demo: true } }]
        }));
        renderBlock();
        expect(await screen.findByText('25% above usual')).toBeInTheDocument();
        expect(screen.getByText(/Rock Night/)).toBeInTheDocument();
        expect(screen.getByRole('link', { name: 'Source' })).toHaveAttribute('href', 'https://tkt.am/e/7');
        expect(screen.getByText(/demo event/)).toBeInTheDocument();
    });

    test('red in Russian, and picking a cheaper date moves the stay', async () => {
        ApiService.getPriceFairness.mockResolvedValue(answer({
            color: 'RED', deviation: 0.45,
            reasons: [{ code: 'ABOVE_MARKET', text: 'На 45% дороже похожих объявлений в этом городе (сравнили с 5).', details: {} }],
            cheaperDates: [{ checkIn: '2026-12-13', checkOut: '2026-12-15', total: 200, saving: 60 }],
            cheaperListings: [{ roomId: 4, name: 'Lake House', city: 'Sevan', perNight: 80, distanceKm: 2.5 }]
        }));
        const onPickDates = jest.fn();
        renderBlock({ onPickDates }, 'ru');

        expect(await screen.findByText('Сильно выше обычного: +45%')).toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: '2026-12-13 – 2026-12-15: дешевле на $60' }));
        expect(onPickDates).toHaveBeenCalledWith(new Date(2026, 11, 13), new Date(2026, 11, 15));
        expect(screen.getByRole('link', { name: 'Lake House' })).toHaveAttribute('href', '/room-details-book/4');
        expect(screen.getByText(/2.5 км отсюда/)).toBeInTheDocument();
    });

    test('not enough data: an honest note instead of a colour', async () => {
        ApiService.getPriceFairness.mockResolvedValue(answer({
            color: null, enoughData: false, market: null, note: 'Not enough similar listings to compare.'
        }));
        renderBlock();
        expect(await screen.findByText('Not enough similar listings to compare.')).toBeInTheDocument();
        expect(screen.queryByText(/usual/)).not.toBeInTheDocument();
    });

    test('nothing without dates or when the check is off or refused; a failure is shown', async () => {
        const { container } = renderBlock({ checkInDate: null });
        expect(container).toBeEmptyDOMElement();
        expect(ApiService.getPriceFairness).not.toHaveBeenCalled();

        ApiService.getPriceFairness.mockResolvedValueOnce(null);
        const off = renderBlock();
        await waitFor(() => expect(ApiService.getPriceFairness).toHaveBeenCalledTimes(1));
        await waitFor(() => expect(off.container).toBeEmptyDOMElement());

        ApiService.getPriceFairness.mockRejectedValueOnce({ response: { status: 400 } });
        const refused = renderBlock();
        await waitFor(() => expect(refused.container).toBeEmptyDOMElement());
        expect(ApiService.getPriceFairness).toHaveBeenCalledTimes(2);

        ApiService.getPriceFairness.mockRejectedValueOnce(new Error('down'));
        renderBlock();
        expect(await screen.findByText('Could not check the price.')).toBeInTheDocument();
    });
});
