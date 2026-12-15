import { render, screen, waitFor } from '@testing-library/react';
import HonestyBlock from './HonestyBlock';
import ApiService from '../../service/ApiService';
import { UiLocaleProvider } from '../../context/UiLocaleContext';
import { UI_LOCALE_KEY } from '../../constants/uiLocale';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: {
        getHonesty: jest.fn()
    }
}));

const view = {
    data: {
        honestyIndex: 50,
        confirmed: ['Wi-Fi'],
        contradicted: [{
            aspect: 'NOISE',
            text: 'В описании: «тихая улица». 3 из 4 гостей пишут иначе.',
            quotes: ['бар под окнами до утра'],
            hostReply: 'Поставили новые окна'
        }]
    }
};

const renderBlock = (locale) => {
    window.localStorage.setItem(UI_LOCALE_KEY, locale);
    return render(
        <UiLocaleProvider>
            <HonestyBlock roomId="9" />
        </UiLocaleProvider>
    );
};

test('guests see only how many reviews were left out, and nothing when none were', async () => {
    const data = { honestyIndex: 80, confirmed: ['Wi-Fi'], contradicted: [], notIndependent: 2 };
    ApiService.getHonesty.mockResolvedValueOnce({ data });
    const { unmount } = render(<UiLocaleProvider><HonestyBlock roomId="3" /></UiLocaleProvider>);
    expect(await screen.findByText(/left out by the independence check: 2/)).toBeInTheDocument();
    unmount();
    ApiService.getHonesty.mockResolvedValueOnce({ data: { ...data, notIndependent: 0 } });
    render(<UiLocaleProvider><HonestyBlock roomId="3" /></UiLocaleProvider>);
    expect(await screen.findByText(/Wi-Fi/)).toBeInTheDocument();
    expect(screen.queryByText(/independence check/)).not.toBeInTheDocument();
});

describe('honesty block on the listing page', () => {
    beforeEach(() => jest.clearAllMocks());
    afterEach(() => window.localStorage.clear());

    test.each([
        ['en', 'Promises and reviews', 'Confirmed by guests', 'Guests say otherwise', 'Host reply:'],
        ['ru', 'Обещания и отзывы', 'Подтверждено гостями', 'Гости пишут иначе', 'Ответ хозяина:'],
        ['hy', 'Խոստումներ և կարծիքներ', 'Հաստատված է հյուրերի կողմից', 'Հյուրերը այլ բան են գրում', 'Տանտիրոջ պատասխանը:']
    ])('renders confirmed and contradicted promises in %s', async (locale, title, confirmed, contradicted, reply) => {
        ApiService.getHonesty.mockResolvedValue(view);
        renderBlock(locale);

        expect(await screen.findByRole('heading', { name: title })).toBeInTheDocument();
        expect(screen.getByText(confirmed)).toBeInTheDocument();
        expect(screen.getByText(contradicted)).toBeInTheDocument();
        expect(screen.getByText('«бар под окнами до утра»')).toBeInTheDocument();
        expect(screen.getByText(reply)).toBeInTheDocument();
        expect(screen.getByRole('img', { name: /: 50\/100$/ })).toBeInTheDocument();
        expect(ApiService.getHonesty).toHaveBeenCalledWith('9', locale);
    });

    test('shows nothing without a published report (204); a failure is said aloud and can be retried', async () => {
        ApiService.getHonesty.mockResolvedValueOnce(null);
        const { container } = renderBlock('en');
        await waitFor(() => expect(ApiService.getHonesty).toHaveBeenCalled());
        await waitFor(() => expect(container).toBeEmptyDOMElement());

        ApiService.getHonesty.mockRejectedValueOnce(new Error('down'));
        ApiService.getHonesty.mockResolvedValueOnce({ data: { honestyIndex: null, confirmed: ['Wi-Fi'], contradicted: [] } });
        renderBlock('en');
        // Silence would look like "no warnings".
        expect(await screen.findByText(/There may still be warnings/)).toBeInTheDocument();
        screen.getByRole('button', { name: 'Retry' }).click();
        expect(await screen.findByText('✓ Wi-Fi')).toBeInTheDocument();
    });

    test('no index ring when fewer than two promises were judged', async () => {
        ApiService.getHonesty.mockResolvedValue({ data: { honestyIndex: null, confirmed: ['Wi-Fi'], contradicted: [] } });
        renderBlock('en');
        expect(await screen.findByText('✓ Wi-Fi')).toBeInTheDocument();
        expect(screen.queryByRole('img')).not.toBeInTheDocument();
    });
});
