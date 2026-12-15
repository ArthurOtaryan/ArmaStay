import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import AiChatWidget from './AiChatWidget';
import ApiService from '../../service/ApiService';
import { UiLocaleProvider } from '../../context/UiLocaleContext';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: {
        isAuthenticated: jest.fn(),
        isLandlord: jest.fn(() => false),
        createChatConversation: jest.fn(),
        sendChatMessageStream: jest.fn()
    }
}));

const renderWidget = (path = '/home') => render(
    <UiLocaleProvider>
        <MemoryRouter initialEntries={[path]}>
            <AiChatWidget />
        </MemoryRouter>
    </UiLocaleProvider>
);

describe('AiChatWidget', () => {
    afterEach(() => jest.clearAllMocks());

    it('shows the hint and the external-AI notice in an empty chat', () => {
        ApiService.isAuthenticated.mockReturnValue(true);
        renderWidget();

        fireEvent.click(document.querySelector('.wchat-fab'));

        expect(screen.getByText(/external AI service/i)).toBeInTheDocument();
        expect(document.querySelectorAll('.wchat-hint')).toHaveLength(2);
    });

    it('is hidden for hosts', () => {
        ApiService.isAuthenticated.mockReturnValue(true);
        ApiService.isLandlord.mockReturnValue(true);
        renderWidget();

        expect(document.querySelector('.wchat-fab')).toBeNull();
    });

    it('the new-conversation button starts over in a new conversation', async () => {
        ApiService.isAuthenticated.mockReturnValue(true);
        ApiService.isLandlord.mockReturnValue(false);
        ApiService.createChatConversation
            .mockResolvedValueOnce({ conversation: { id: 11 } })
            .mockResolvedValueOnce({ conversation: { id: 12 } });
        ApiService.sendChatMessageStream.mockImplementation((id, text) =>
            Promise.resolve({ id: `a-${id}`, role: 'ASSISTANT', content: `reply in ${id}` }));
        renderWidget();
        fireEvent.click(document.querySelector('.wchat-fab'));

        const send = (text) => {
            fireEvent.change(document.querySelector('.wchat-form input'), { target: { value: text } });
            fireEvent.submit(document.querySelector('.wchat-form'));
        };
        send('first');
        expect(await screen.findByText('reply in 11')).toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', { name: 'New conversation' }));
        expect(screen.queryByText('reply in 11')).not.toBeInTheDocument();
        send('second');
        expect(await screen.findByText('reply in 12')).toBeInTheDocument();
        await waitFor(() => expect(ApiService.sendChatMessageStream.mock.calls[1][0]).toBe(12));
    });
});
