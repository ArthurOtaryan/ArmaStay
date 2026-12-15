import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import AdminHonestyPage, { parseReviewLines } from './AdminHonestyPage';
import ApiService from '../../service/ApiService';
import { UiLocaleProvider } from '../../context/UiLocaleContext';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: {
        getAdminHonesty: jest.fn(),
        dismissHonestyFlag: jest.fn(),
        previewHonesty: jest.fn(),
        startHonestyBackfill: jest.fn(),
        getHonestyBackfill: jest.fn(),
        removeHonestyReply: jest.fn()
    }
}));

const row = {
    roomId: 7, hotelName: 'Lake House', city: 'Sevan', status: 'PUBLISHED', honestyIndex: 40, daysUntilPublic: null,
    claims: [{ aspect: 'NOISE', aspectLabel: 'Noise', sourceQuote: 'quiet', status: 'CONTRADICTED', supporting: 0, contradicting: 3,
        quotes: ['loud music'], dismissed: false, hostReply: null }]
};

const renderPage = () => render(
    <UiLocaleProvider>
        <MemoryRouter><AdminHonestyPage /></MemoryRouter>
    </UiLocaleProvider>
);

describe('admin listing honesty page', () => {
    beforeEach(() => jest.clearAllMocks());

    test('parses pasted reviews with an optional rating', () => {
        expect(parseReviewLines('2 | Very noisy\n\n  Nice view  ')).toEqual([
            { rating: 2, text: 'Very noisy' },
            { rating: null, text: 'Nice view' }
        ]);
    });

    test('dismissing a flag needs a reason', async () => {
        ApiService.getAdminHonesty.mockResolvedValue({ data: [row] });
        ApiService.dismissHonestyFlag.mockResolvedValue({ statusCode: 200 });
        renderPage();

        expect(await screen.findByText('«loud music»')).toBeInTheDocument();
        const button = screen.getByRole('button', { name: 'Dismiss flag' });
        expect(button).toBeDisabled();
        fireEvent.change(screen.getByRole('textbox', { name: 'Reason (required)' }), { target: { value: 'Bar closed' } });
        fireEvent.click(button);
        await waitFor(() => expect(ApiService.dismissHonestyFlag).toHaveBeenCalledWith(7, 'NOISE', 'Bar closed'));
        await waitFor(() => expect(ApiService.getAdminHonesty).toHaveBeenCalledTimes(2));
    });

    test('the admin removes an inappropriate host reply', async () => {
        ApiService.getAdminHonesty.mockResolvedValue({ data: [{ ...row, claims: [{ ...row.claims[0], hostReply: 'Rude words' }] }] });
        ApiService.removeHonestyReply.mockResolvedValue({ statusCode: 200 });
        renderPage();

        fireEvent.click(await screen.findByRole('button', { name: 'Remove host reply' }));
        await waitFor(() => expect(ApiService.removeHonestyReply).toHaveBeenCalledWith(7, 'NOISE'));
        await waitFor(() => expect(ApiService.getAdminHonesty).toHaveBeenCalledTimes(2));
    });

    test('the text check shows the result or the provider error', async () => {
        ApiService.getAdminHonesty.mockResolvedValue({ data: [] });
        ApiService.previewHonesty.mockResolvedValueOnce({
            data: { honestyIndex: null, stats: { llmCalls: 2, ms: 900, model: 'm' }, guestsOftenMention: [],
                claims: [{ aspect: 'NOISE', aspectLabel: 'Noise', sourceQuote: 'quiet', status: 'NO_DATA', supporting: 0, contradicting: 1, quotes: [] }] }
        }).mockRejectedValueOnce({ response: { status: 503, data: { message: 'The AI provider is not available, so the text could not be checked' } } });
        renderPage();

        expect(await screen.findByText('No reports yet.')).toBeInTheDocument();
        fireEvent.change(screen.getByLabelText('Listing description'), { target: { value: 'A quiet flat' } });
        fireEvent.change(screen.getByLabelText(/Reviews, one per line/), { target: { value: '2 | Loud' } });
        fireEvent.click(screen.getByRole('button', { name: 'Check' }));

        expect(await screen.findByText('2 model calls, 900 ms, model m')).toBeInTheDocument();
        expect(ApiService.previewHonesty).toHaveBeenCalledWith('A quiet flat', [{ rating: 2, text: 'Loud' }], 'en');
        expect(screen.getByText('Not enough reviews')).toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', { name: 'Check' }));
        expect(await screen.findByText(/AI provider is not available right now/)).toBeInTheDocument();
    });
});
