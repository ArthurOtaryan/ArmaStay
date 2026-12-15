import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import FavoritesSection, { savedDate, sortFavorites } from './FavoritesSection';
import ApiService from '../../service/ApiService';
import { COPY } from '../../constants/uiCopy';
import { UI_LOCALE_KEY } from '../../constants/uiLocale';
import { UiLocaleProvider } from '../../context/UiLocaleContext';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: {
        getFavorites: jest.fn(), removeFavorite: jest.fn(), removeFavoriteEntry: jest.fn(), saveFavoriteNote: jest.fn()
    }
}));
jest.mock('../../context/FxRatesContext', () => ({
    useMoney: () => ({ formatMoney: (value) => `${value}$`, formatMoneyPerNight: (value) => `${value}$ / night` })
}));

const year = new Date().getFullYear();
const cards = [
    { id: 1, roomId: 11, available: true, title: 'Quiet Loft', city: 'Yerevan', photoUrl: '/a.jpg', price: 45, avgRating: 4.2,
        reviewCount: 5, savedAt: `${year}-11-12T10:00:00`, note: 'для поездки летом с семьёй', priceDrop: 15,
        changes: [{ kind: 'FLAG', aspect: 'NOISE', text: 'Появился флаг: гости пишут, что шумно' },
            { kind: 'CONFIRMED', aspect: 'WIFI', text: 'Подтверждено гостями: Wi-Fi' }] },
    { id: 2, roomId: null, available: false, title: 'Gone House', city: 'Sevan', savedAt: `${year}-10-01T10:00:00` },
    { id: 3, roomId: 13, available: true, title: 'New Flat', city: 'Gyumri', price: 30, reviewCount: 0,
        savedAt: `${year - 1}-09-01T10:00:00`, changes: [] }
];

const renderSection = () => render(
    <UiLocaleProvider><MemoryRouter><FavoritesSection /></MemoryRouter></UiLocaleProvider>
);
const tile = async (title) => (await screen.findByRole('heading', { name: title })).closest('li');

describe('my favorites', () => {
    beforeEach(() => {
        jest.resetAllMocks();
        window.localStorage.clear();
        ApiService.getFavorites.mockResolvedValue({ data: cards });
    });

    test('a card shows everything, in Russian, with what has changed', async () => {
        window.localStorage.setItem(UI_LOCALE_KEY, 'ru');
        renderSection();
        const loft = within(await tile('Quiet Loft'));
        expect(ApiService.getFavorites).toHaveBeenCalledWith('ru');
        expect(loft.getByText('Yerevan')).toBeInTheDocument();
        expect(loft.getByText('★ 4.2 (5)')).toBeInTheDocument();
        expect(loft.getByText('45$ / night')).toBeInTheDocument();
        expect(loft.getByText('сохранено 12 ноября')).toBeInTheDocument();
        expect(loft.getByText('«для поездки летом с семьёй»')).toBeInTheDocument();
        expect(loft.getByText(/−15\$ с момента сохранения/)).toBeInTheDocument();
        expect(loft.getByText(/Появился флаг: гости пишут, что шумно/)).toHaveClass('is-flag');
        expect(loft.getByText(/Подтверждено гостями: Wi-Fi/)).not.toHaveClass('is-flag');
        expect(loft.getByRole('link', { name: 'Открыть' })).toHaveAttribute('href', '/room-details-book/11');
    });

    test('an unavailable card stays, grey, without a link or a price, and can be removed by its own id', async () => {
        ApiService.removeFavoriteEntry.mockResolvedValue({});
        renderSection();
        const gone = await tile('Gone House');
        expect(gone).toHaveClass('is-unavailable');
        expect(within(gone).getByText('Not available now')).toBeInTheDocument();
        expect(within(gone).queryByRole('link')).not.toBeInTheDocument();
        expect(within(gone).queryByText(/night/)).not.toBeInTheDocument();
        fireEvent.click(within(gone).getByRole('button', { name: 'Remove: Gone House' }));
        await waitFor(() => expect(gone).not.toBeInTheDocument());
        expect(ApiService.removeFavoriteEntry).toHaveBeenCalledWith(2);
        expect(ApiService.removeFavorite).not.toHaveBeenCalled();
    });

    test('a refused removal keeps the card and says so', async () => {
        ApiService.removeFavorite.mockRejectedValue(new Error('offline'));
        renderSection();
        fireEvent.click(within(await tile('New Flat')).getByRole('button', { name: 'Remove: New Flat' }));
        expect(await screen.findByRole('alert')).toBeInTheDocument();
        expect(screen.getByRole('heading', { name: 'New Flat' })).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Remove: New Flat' })).toBeEnabled();
    });

    test('a note is edited in place', async () => {
        ApiService.saveFavoriteNote.mockResolvedValue({ data: { note: 'for the parents' } });
        renderSection();
        const flat = within(await tile('New Flat'));
        fireEvent.click(flat.getByRole('button', { name: 'Add a note' }));
        const field = flat.getByRole('textbox', { name: 'Add a note' });
        expect(field).toHaveAttribute('maxLength', '200');
        fireEvent.change(field, { target: { value: ' for the parents ' } });
        fireEvent.click(flat.getByRole('button', { name: 'Save' }));
        expect(await flat.findByText('«for the parents»')).toBeInTheDocument();
        expect(ApiService.saveFavoriteNote).toHaveBeenCalledWith(13, 'for the parents');
        expect(flat.getByRole('button', { name: 'Edit the note' })).toBeInTheDocument();
    });

    test('sorting by price and rating puts unavailable and unrated cards last', async () => {
        renderSection();
        await tile('Quiet Loft');
        const titles = () => screen.getAllByRole('heading', { level: 3 }).map((heading) => heading.textContent);
        expect(titles()).toEqual(['Quiet Loft', 'Gone House', 'New Flat']);
        fireEvent.change(screen.getByRole('combobox'), { target: { value: 'price' } });
        expect(titles()).toEqual(['New Flat', 'Quiet Loft', 'Gone House']);
        fireEvent.change(screen.getByRole('combobox'), { target: { value: 'rating' } });
        expect(titles()).toEqual(['Quiet Loft', 'Gone House', 'New Flat']);
        expect(sortFavorites(cards, 'saved')).toBe(cards);
    });

    test('empty, failed with a retry, and switched off', async () => {
        ApiService.getFavorites.mockResolvedValueOnce({ data: [] });
        const empty = renderSection();
        expect(await screen.findByText('Tap ❤️ on a place you like to come back to it later')).toBeInTheDocument();
        empty.unmount();

        ApiService.getFavorites.mockRejectedValueOnce({ response: { status: 500 } });
        const failed = renderSection();
        fireEvent.click(await screen.findByRole('button', { name: 'Try again' }));
        expect(await screen.findByRole('heading', { name: 'Quiet Loft' })).toBeInTheDocument();
        failed.unmount();

        ApiService.getFavorites.mockRejectedValueOnce({ response: { status: 404 } });
        const { container } = renderSection();
        await waitFor(() => expect(container).toBeEmptyDOMElement());
    });

    test('dates and texts exist in three languages', () => {
        expect(savedDate('2026-11-12T10:00:00', 'ru', new Date('2026-12-01'))).toBe('12 ноября');
        expect(savedDate('2025-11-12T10:00:00', 'en', new Date('2026-12-01'))).toBe('12 November 2025');
        // Chromium has no Armenian month names, so they must not come from toLocaleDateString.
        expect(savedDate('2026-11-12T10:00:00', 'hy', new Date('2026-12-01'))).toBe('նոյեմբերի 12');
        expect(savedDate('2025-01-05T10:00:00', 'hy', new Date('2026-12-01'))).toBe('հունվարի 5, 2025');
        expect(savedDate('bad', 'en')).toBe('');
        expect(COPY.favorites.empty.ru).toBe('Нажмите ❤️ на понравившемся жилье, чтобы вернуться к нему позже');
        Object.entries(COPY.favorites).forEach(([key, entry]) => {
            ['en', 'ru', 'hy'].forEach((lang) => expect([key, lang, Boolean(entry[lang])]).toEqual([key, lang, true]));
        });
    });
});
