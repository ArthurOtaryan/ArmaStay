import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import LandlordReviewsPage from './LandlordReviewsPage';
import ApiService from '../../service/ApiService';
import { UiLocaleProvider } from '../../context/UiLocaleContext';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: { getLandlordReviews: jest.fn(), replyToReview: jest.fn(), removeReviewReply: jest.fn() }
}));

const renderPage = () => render(<UiLocaleProvider><MemoryRouter><LandlordReviewsPage /></MemoryRouter></UiLocaleProvider>);

test('host answers an unanswered review and sees the reply', async () => {
    ApiService.getLandlordReviews.mockResolvedValue({ reviewList: [
        { id: 5, rating: 3, comment: 'Noisy street', createdAt: '2026-11-02T10:00:00', user: { firstName: 'Ani' }, room: { id: 9 } },
        { id: 6, rating: 5, comment: 'Lovely', createdAt: '2026-11-01T10:00:00', user: { firstName: 'Tom' }, room: { id: 9 }, hostReply: 'Thanks!' }
    ] });
    ApiService.replyToReview.mockResolvedValue({ review: { id: 5, hostReply: 'We added double glazing.' } });

    renderPage();

    expect(await screen.findByText('Waiting for your reply: 1')).toBeInTheDocument();
    expect(screen.getByText('Thanks!')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Reply' }));
    fireEvent.change(screen.getByRole('textbox', { name: 'Reply' }), { target: { value: 'We added double glazing.' } });
    fireEvent.click(screen.getByRole('button', { name: 'Publish' }));

    await waitFor(() => expect(screen.getByText('We added double glazing.')).toBeInTheDocument());
    expect(ApiService.replyToReview).toHaveBeenCalledWith(5, 'We added double glazing.');
    await waitFor(() => expect(screen.queryByText(/Waiting for your reply/)).toBeNull());
    expect(screen.getAllByText('Reply from the host')).toHaveLength(2);
});
