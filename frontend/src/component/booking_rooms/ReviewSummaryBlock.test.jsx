import { render, screen, waitFor } from '@testing-library/react';
import ReviewSummaryBlock from './ReviewSummaryBlock';
import ApiService from '../../service/ApiService';
import { UiLocaleProvider } from '../../context/UiLocaleContext';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: {
        getReviewSummary: jest.fn()
    }
}));

const renderBlock = () => render(
    <UiLocaleProvider>
        <ReviewSummaryBlock roomId="9" />
    </UiLocaleProvider>
);

describe('review summary block', () => {
    beforeEach(() => jest.clearAllMocks());

    test('lists praise and complaints from the AI summary', async () => {
        ApiService.getReviewSummary.mockResolvedValue({
            data: { praised: ['Clean rooms', 'Lake view'], complaints: ['Slow Wi-Fi'], reviewCount: 7 }
        });

        renderBlock();

        expect(await screen.findByText('Clean rooms')).toBeInTheDocument();
        expect(screen.getByText('Slow Wi-Fi')).toBeInTheDocument();
        expect(screen.getByText(/AI summary of 7 reviews/)).toBeInTheDocument();
        expect(ApiService.getReviewSummary).toHaveBeenCalledWith('9', 'en');
    });

    test('shows nothing when there is no summary; a failure is shown', async () => {
        ApiService.getReviewSummary.mockResolvedValueOnce({ data: null });
        const { container } = renderBlock();
        await waitFor(() => expect(ApiService.getReviewSummary).toHaveBeenCalled());
        await waitFor(() => expect(container).toBeEmptyDOMElement());

        ApiService.getReviewSummary.mockRejectedValueOnce(new Error('down'));
        renderBlock();
        expect(await screen.findByText('Could not load the review summary.')).toBeInTheDocument();
    });
});
