import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import ReviewDisputes from './ReviewDisputes';
import ApiService from '../../service/ApiService';
import { COPY } from '../../constants/uiCopy';
import { UiLocaleProvider } from '../../context/UiLocaleContext';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: { getReviewDisputes: jest.fn(), disputeReview: jest.fn() }
}));

const review = (extra) => ({ reviewId: 5, rating: 1, date: '2026-11-20', aspects: ['Quiet / noise'], quotes: ['loud bar'], dispute: null, disputeReason: null, ...extra });
const renderBlock = () => render(<UiLocaleProvider><ReviewDisputes roomId="9" /></UiLocaleProvider>);

describe('host review disputes', () => {
    beforeEach(() => {
        jest.resetAllMocks();
        window.localStorage.clear();
    });

    test('sends a dispute and shows its state', async () => {
        ApiService.getReviewDisputes
            .mockResolvedValueOnce({ data: { burst: null, heldFlags: [], disputesLeft: 3, reviews: [review()] } })
            .mockResolvedValueOnce({ data: { burst: null, heldFlags: [], disputesLeft: 2, reviews: [review({ dispute: 'OPEN' })] } });
        ApiService.disputeReview.mockResolvedValue({});
        renderBlock();

        fireEvent.click(await screen.findByRole('button', { name: 'Dispute' }));
        const send = screen.getByRole('button', { name: 'Send for checking' });
        expect(send).toBeDisabled();
        fireEvent.change(screen.getByLabelText(/Why is this review not fair/), { target: { value: 'Never stayed here' } });
        fireEvent.click(send);

        expect(await screen.findByText('Dispute: being checked')).toBeInTheDocument();
        expect(ApiService.disputeReview).toHaveBeenCalledWith('9', 5, 'Never stayed here');
        expect(screen.queryByRole('button', { name: 'Dispute' })).not.toBeInTheDocument();
    });

    test('the wave notice and the admin answer', async () => {
        ApiService.getReviewDisputes.mockResolvedValue({ data: {
            burst: { detectedAt: '2026-11-29T10:00' }, heldFlags: ['Wi-Fi'], disputesLeft: 0,
            reviews: [review({ dispute: 'EXCLUDED', disputeReason: 'no stay' }), review({ reviewId: 6 })]
        } });
        renderBlock();
        expect(await screen.findByRole('status')).toHaveTextContent('unusual wave of reviews');
        expect(screen.getByText(/Waiting for the check: Wi-Fi/)).toBeInTheDocument();
        expect(screen.getByText(/no stay/)).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: 'Dispute' })).not.toBeInTheDocument();
    });

    test('the monthly limit is explained in the interface language', async () => {
        ApiService.getReviewDisputes.mockResolvedValue({ data: { burst: null, heldFlags: [], disputesLeft: 1, reviews: [review()] } });
        ApiService.disputeReview.mockRejectedValue({ response: { status: 429 } });
        renderBlock();
        fireEvent.click(await screen.findByRole('button', { name: 'Dispute' }));
        fireEvent.change(screen.getByLabelText(/Why is this review not fair/), { target: { value: 'x' } });
        fireEvent.click(screen.getByRole('button', { name: 'Send for checking' }));
        expect(await screen.findByRole('alert')).toHaveTextContent('limit of disputes');
    });

    test('nothing is shown without flags or a wave, or when the request fails', async () => {
        ApiService.getReviewDisputes.mockRejectedValue(new Error('down'));
        const { container } = renderBlock();
        await waitFor(() => expect(ApiService.getReviewDisputes).toHaveBeenCalled());
        expect(container).toBeEmptyDOMElement();
    });

    test('every text exists in three languages', () => {
        const check = (node, path) => {
            if (node.en !== undefined) {
                ['en', 'ru', 'hy'].forEach((lang) => expect([path, lang, Boolean(node[lang])]).toEqual([path, lang, true]));
            } else {
                Object.entries(node).forEach(([key, value]) => check(value, `${path}.${key}`));
            }
        };
        check(COPY.trust, 'trust');
    });
});
