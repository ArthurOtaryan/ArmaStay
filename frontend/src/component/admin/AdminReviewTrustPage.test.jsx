import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import AdminReviewTrustPage from './AdminReviewTrustPage';
import ApiService from '../../service/ApiService';
import { UiLocaleProvider } from '../../context/UiLocaleContext';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: {
        getReviewTrustQueue: jest.fn(), getReviewTrustRoom: jest.fn(), decideReviewTrust: jest.fn(), closeReviewBurst: jest.fn()
    }
}));

const review = {
    reviewId: 5, rating: 1, comment: 'Terrible', date: '2026-11-20', weight: 0.48, flags: ['NEW_ACCOUNT', 'LINKED_ACCOUNTS'],
    clusterId: 4, clusterSize: 2, stays: [{ checkIn: '2026-11-10', checkOut: '2026-11-12', paidOnline: true }],
    decisions: [{ counts: true, reason: 'first look', at: '2026-11-21T10:00' }]
};
const queue = {
    bursts: [{ roomId: 7, hotelName: 'Wave House', city: 'Goris', negativeCount: 4, usualCount: 0.5, heldFlags: ['Wi-Fi'] }],
    disputes: [{ disputeId: 1, roomId: 9, hotelName: 'Quiet Flat', city: 'Yerevan', text: 'Never stayed', review }]
};

const renderPage = () => render(<UiLocaleProvider><MemoryRouter><AdminReviewTrustPage /></MemoryRouter></UiLocaleProvider>);

describe('admin review trust page', () => {
    beforeEach(() => {
        jest.resetAllMocks();
        window.localStorage.clear();
        ApiService.getReviewTrustQueue.mockResolvedValue({ data: queue });
    });

    test('shows waves, disputes, weight, flags, stay and earlier decisions', async () => {
        renderPage();
        expect(await screen.findByText('Wave House · Goris')).toBeInTheDocument();
        expect(screen.getByText('Bad reviews in the wave: 4, usual for such a period: 0.5')).toBeInTheDocument();
        expect(screen.getByText(/Never stayed/)).toBeInTheDocument();
        expect(screen.getByText(/Weight: 0.48 · Linked reviews: 2/)).toBeInTheDocument();
        expect(screen.getByText('new account')).toBeInTheDocument();
        expect(screen.getByText(/2026-11-10 – 2026-11-12 \(paid online\)/)).toBeInTheDocument();
        expect(screen.getByText(/first look/)).toBeInTheDocument();
    });

    test('a flag lost only because its guests are new can be opened and checked', async () => {
        ApiService.getReviewTrustQueue.mockResolvedValue({
            data: { bursts: [], disputes: [], newcomers: [{ roomId: 3, hotelName: 'New Guests House', city: 'Goris', flags: ['Noise'] }] }
        });
        ApiService.getReviewTrustRoom.mockResolvedValue({ data: { roomId: 3, hotelName: 'New Guests House', reviews: [review] } });
        renderPage();
        const card = (await screen.findByText('New Guests House · Goris')).closest('article');
        expect(within(card).getByText(/Noise/)).toBeInTheDocument();
        fireEvent.click(within(card).getByRole('button', { name: 'All reviews of the listing' }));
        await waitFor(() => expect(ApiService.getReviewTrustRoom).toHaveBeenCalledWith(3));
    });

    test('a decision needs a reason and reloads the queue', async () => {
        ApiService.decideReviewTrust.mockResolvedValue({ data: { roomId: 9, reviews: [] } });
        renderPage();
        const exclude = await screen.findByRole('button', { name: 'Do not count in the check' });
        expect(exclude).toBeDisabled();
        fireEvent.change(screen.getByLabelText('Reason (required)'), { target: { value: ' no stay ' } });
        fireEvent.click(exclude);
        await waitFor(() => expect(ApiService.decideReviewTrust).toHaveBeenCalledWith(5, false, 'no stay'));
        await waitFor(() => expect(ApiService.getReviewTrustQueue).toHaveBeenCalledTimes(2));
    });

    test('opens all reviews of a listing and closes a wave', async () => {
        ApiService.getReviewTrustRoom.mockResolvedValue({ data: { roomId: 7, hotelName: 'Wave House', reviews: [{ ...review, stays: [] }] } });
        ApiService.closeReviewBurst.mockResolvedValue({ data: { roomId: 7, reviews: [] } });
        renderPage();
        const card = (await screen.findByText('Wave House · Goris')).closest('article');
        fireEvent.click(within(card).getByRole('button', { name: 'All reviews of the listing' }));
        expect(await screen.findByText(/no stay found/)).toBeInTheDocument();
        fireEvent.click(within(card).getByRole('button', { name: 'Checked: count these reviews' }));
        await waitFor(() => expect(ApiService.closeReviewBurst).toHaveBeenCalledWith(7, ''));
    });

    test('a failed load is shown', async () => {
        ApiService.getReviewTrustQueue.mockRejectedValue(new Error('down'));
        renderPage();
        expect(await screen.findByRole('alert')).toHaveTextContent('down');
    });
});
