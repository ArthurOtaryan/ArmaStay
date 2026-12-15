import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import DemoResetPanel from './DemoResetPanel';
import ApiService from '../../service/ApiService';
import { COPY } from '../../constants/uiCopy';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: { getDemoResetAvailable: jest.fn(), getDemoResetPreview: jest.fn(), resetDemo: jest.fn() }
}));

describe('"Prepare the demo"', () => {
    beforeEach(() => {
        jest.clearAllMocks();
        ApiService.getDemoResetAvailable.mockResolvedValue(true);
        ApiService.getDemoResetPreview.mockResolvedValue({
            data: { database: 'some_db', rows: { bookings: 4, favorites: 5, blocks: 0 }, total: 9, testPayments: 1 }
        });
    });

    const openPreview = async () => {
        userEvent.click(await screen.findByRole('button', { name: 'Prepare the demo' }));
        return screen.findByLabelText(/type the database name/);
    };

    const confirmReset = async () => {
        userEvent.type(await openPreview(), 'some_db');
        userEvent.click(screen.getByRole('button', { name: 'Delete and prepare' }));
    };

    test('nothing is shown when the server has no reset (production)', async () => {
        ApiService.getDemoResetAvailable.mockRejectedValue({ response: { status: 404 } });
        const { container } = render(<DemoResetPanel />);
        await waitFor(() => expect(ApiService.getDemoResetAvailable).toHaveBeenCalled());
        expect(container).toBeEmptyDOMElement();
    });

    test('shows the database and the rows first; without its exact name nothing is sent', async () => {
        render(<DemoResetPanel />);
        const input = await openPreview();
        expect(screen.getByText('some_db')).toBeInTheDocument();
        expect(screen.getByText('Rows to delete: 9')).toBeInTheDocument();
        expect(screen.getByText('Bookings: 4')).toBeInTheDocument();
        expect(screen.queryByText(/Closed dates/)).not.toBeInTheDocument();
        expect(screen.getByText(/Test payments not refunded in Stripe: 1/)).toBeInTheDocument();
        expect(screen.getByText(/permanently deletes/)).toBeInTheDocument();

        const run = screen.getByRole('button', { name: 'Delete and prepare' });
        expect(run).toBeDisabled();
        userEvent.type(input, 'SOME_DB{enter}');
        expect(run).toBeDisabled();
        fireEvent.submit(screen.getByRole('form'));
        userEvent.click(screen.getByRole('button', { name: 'Cancel' }));
        expect(await openPreview()).toHaveValue('');
        expect(ApiService.resetDemo).not.toHaveBeenCalled();
    });

    test('a failed preview shows the reason and offers no reset', async () => {
        ApiService.getDemoResetPreview.mockRejectedValue({ response: { data: { message: 'The dev seed users are missing' } } });
        render(<DemoResetPanel />);
        userEvent.click(await screen.findByRole('button', { name: 'Prepare the demo' }));
        expect(await screen.findByRole('alert')).toHaveTextContent('The dev seed users are missing');
        expect(screen.queryByRole('button', { name: 'Delete and prepare' })).not.toBeInTheDocument();
    });

    test('shows which scenes are ready, the concert date and what was kept', async () => {
        ApiService.resetDemo.mockResolvedValue({
            data: {
                scenes: [{ id: 'events', ready: true }, { id: 'honesty', ready: false }],
                concertDate: '2026-12-12',
                modelQueued: ['Demo: Quiet flat'],
                warnings: [{ code: 'BOOKINGS_KEPT', detail: '2' }]
            }
        });
        render(<DemoResetPanel />);
        await confirmReset();
        expect(await screen.findByText('Some scenes are not ready.')).toBeInTheDocument();
        expect(screen.getByText(/Events: ready/)).toBeInTheDocument();
        expect(screen.getByText(/Listing honesty: not ready/)).toBeInTheDocument();
        expect(screen.getByText(/2026-12-12/)).toBeInTheDocument();
        expect(screen.getByText(/Demo: Quiet flat/)).toBeInTheDocument();
        expect(screen.getByText(/bookings kept on demo listings: 2/)).toBeInTheDocument();
        expect(ApiService.resetDemo.mock.calls).toEqual([['some_db']]);
    });

    test('a refusal is shown with its reason', async () => {
        ApiService.resetDemo.mockRejectedValue({ response: { data: { message: 'A demo reset is already running' } } });
        render(<DemoResetPanel />);
        await confirmReset();
        expect(await screen.findByRole('alert')).toHaveTextContent('A demo reset is already running');
        expect(screen.getByRole('button', { name: 'Prepare the demo' })).toBeEnabled();
    });

    test('every scene, warning and text exists in three languages', () => {
        ['events', 'price', 'honesty', 'protection', 'route', 'amenities', 'trip', 'concierge', 'favorites']
            .forEach((id) => expect(COPY.demoReset[`scene_${id}`]).toBeDefined());
        ['cases', 'signals', 'routeLegs', 'routeSteps', 'routes', 'bookings', 'favorites', 'prices', 'blocks', 'disputes',
            'decisions', 'bursts', 'overrides', 'events', 'reviews', 'hostReplies']
            .forEach((kind) => expect(COPY.demoReset[`row_${kind}`]).toBeDefined());
        ['EVENT_KEPT', 'BOOKINGS_KEPT', 'TEST_PAYMENTS', 'HONESTY_BUSY']
            .forEach((code) => expect(COPY.demoReset[`warn_${code}`]).toBeDefined());
        Object.entries(COPY.demoReset).forEach(([key, entry]) => {
            ['en', 'ru', 'hy'].forEach((lang) => expect([key, lang, Boolean(entry[lang])]).toEqual([key, lang, true]));
        });
    });
});
