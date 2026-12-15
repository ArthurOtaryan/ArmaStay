import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import ManageEventsPage from './ManageEventsPage';
import ApiService from '../../service/ApiService';
import { UiLocaleProvider } from '../../context/UiLocaleContext';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: {
        getAdminEvents: jest.fn(),
        setEventStatus: jest.fn(),
        extractEvents: jest.fn(),
        saveExtractedEvents: jest.fn(),
        runEventCollector: jest.fn()
    }
}));

const pending = {
    id: 3,
    title: 'Demo: Gyumri Craft Festival',
    startsOn: '2026-12-05',
    endsOn: '2026-12-07',
    city: 'Gyumri',
    venueName: 'Vardanants Square',
    category: 'FESTIVAL',
    popularity: 3,
    audienceScope: 'NATIONAL',
    status: 'PENDING_REVIEW',
    demo: true,
    sourceUrl: 'https://example.am/fest',
    sourceName: 'example.am',
    sourceExcerpt: '5–7 декабря на площади Вардананц'
};

const renderPage = () => render(
    <UiLocaleProvider>
        <ManageEventsPage />
    </UiLocaleProvider>
);

describe('admin events page', () => {
    beforeEach(() => {
        jest.clearAllMocks();
        ApiService.getAdminEvents.mockResolvedValue({ eventList: [pending] });
    });

    test('shows events to review with source, proof and demo badge, and approves one', async () => {
        ApiService.setEventStatus.mockResolvedValue({ statusCode: 200 });
        renderPage();

        expect(await screen.findByText('Demo: Gyumri Craft Festival')).toBeInTheDocument();
        expect(ApiService.getAdminEvents).toHaveBeenCalledWith('PENDING_REVIEW');
        expect(screen.getByText('demo')).toBeInTheDocument();
        expect(screen.getByRole('link', { name: 'example.am' })).toHaveAttribute('href', 'https://example.am/fest');
        expect(screen.getByText('5–7 декабря на площади Вардананц')).toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', { name: 'Approve' }));
        await waitFor(() => expect(ApiService.setEventStatus).toHaveBeenCalledWith(3, 'approve'));
    });

    test('without the AI provider the page says in its own language to enter the event by hand', async () => {
        window.localStorage.setItem('hb-ui-locale', 'ru');
        ApiService.getAdminEvents.mockResolvedValue({ eventList: [] });
        ApiService.extractEvents.mockRejectedValue({ response: { status: 503, data: { message: 'The AI provider is not available' } } });
        const { container } = renderPage();
        fireEvent.change(container.querySelector('textarea'), { target: { value: 'Фестиваль 12.12.2026' } });
        fireEvent.click(screen.getByRole('button', { name: 'Извлечь события' }));
        expect(await screen.findByText('ИИ сейчас недоступен. Добавьте событие вручную.')).toBeInTheDocument();
        window.localStorage.clear();
    });

    test('extracts from pasted text, previews and saves only the kept events', async () => {
        const found = [
            { ...pending, title: 'Jazz Night', demo: false, status: 'PENDING_REVIEW' },
            { ...pending, title: 'Doubtful Gala', demo: false, status: 'PENDING_REVIEW' }
        ];
        ApiService.extractEvents.mockResolvedValue({ eventList: found, message: 'Extracted 3, accepted 2' });
        ApiService.saveExtractedEvents.mockResolvedValue({ statusCode: 200, eventList: [found[0]] });
        renderPage();
        await screen.findByText('Demo: Gyumri Craft Festival');

        fireEvent.change(screen.getByPlaceholderText('Announcement text'), { target: { value: 'Jazz Night 28.11.2026' } });
        fireEvent.click(screen.getByRole('button', { name: 'Extract events' }));

        expect(await screen.findByText('Jazz Night')).toBeInTheDocument();
        expect(ApiService.extractEvents).toHaveBeenCalledWith({ text: 'Jazz Night 28.11.2026' });
        fireEvent.click(screen.getAllByRole('checkbox')[1]);
        fireEvent.click(screen.getByRole('button', { name: 'Save selected for review' }));

        await waitFor(() => expect(ApiService.saveExtractedEvents).toHaveBeenCalledWith([found[0]]));
    });
});
