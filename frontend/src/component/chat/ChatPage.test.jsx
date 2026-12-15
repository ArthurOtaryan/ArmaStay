import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import ChatPage from './ChatPage';
import ApiService from '../../service/ApiService';
import { saveChatDraft } from '../../service/chatDraft';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: {
        getChatConversations: jest.fn(),
        getChatMessages: jest.fn(),
        createChatConversation: jest.fn(),
        sendChatMessageStream: jest.fn()
    }
}));

const renderChat = () => render(<MemoryRouter><ChatPage /></MemoryRouter>);

describe('request from the home page', () => {
    beforeEach(() => {
        jest.clearAllMocks();
        window.sessionStorage.clear();
        ApiService.getChatConversations.mockResolvedValue({ conversationList: [{ id: 7, title: 'Old chat' }] });
        ApiService.getChatMessages.mockResolvedValue({ chatMessageList: [{ id: 1, role: 'USER', content: 'old message' }] });
        ApiService.createChatConversation.mockResolvedValue({ conversation: { id: 8, title: 'New chat' } });
        ApiService.sendChatMessageStream.mockResolvedValue({ id: 2, role: 'ASSISTANT', content: 'three quiet flats' });
    });

    test('is sent once, in a new conversation, without old messages', async () => {
        saveChatDraft('quiet flat in Yerevan');
        renderChat();
        expect(await screen.findByText('three quiet flats')).toBeInTheDocument();
        expect(screen.getByText('quiet flat in Yerevan')).toBeInTheDocument();
        expect(screen.queryByText('old message')).not.toBeInTheDocument();
        expect(ApiService.sendChatMessageStream).toHaveBeenCalledTimes(1);
        expect(ApiService.sendChatMessageStream.mock.calls[0].slice(0, 2)).toEqual([8, 'quiet flat in Yerevan']);
        expect(ApiService.getChatMessages).not.toHaveBeenCalled();
    });

    test('a stay found around an event is a link that keeps the event', async () => {
        ApiService.getChatMessages.mockResolvedValue({ chatMessageList: [{ id: 1, role: 'ASSISTANT',
            content: '1. Opera Flat [Բացել](/room-details-book/147?event=20) and /room-details-book/9?event=20' }] });
        renderChat();
        expect(await screen.findByRole('link', { name: 'Բացել' })).toHaveAttribute('href', '/room-details-book/147?event=20');
        expect(screen.getByRole('link', { name: 'Open room' })).toHaveAttribute('href', '/room-details-book/9?event=20');
        expect(screen.queryByText(/\?event=20\)/)).not.toBeInTheDocument();
    });

    test('without it nothing is sent and the latest conversation opens', async () => {
        renderChat();
        expect(await screen.findByText('old message')).toBeInTheDocument();
        expect(ApiService.sendChatMessageStream).not.toHaveBeenCalled();
        expect(ApiService.createChatConversation).not.toHaveBeenCalled();
    });

    test('stays in the input when the conversation cannot be created', async () => {
        ApiService.createChatConversation.mockRejectedValue(new Error('Server is down'));
        saveChatDraft('quiet flat in Yerevan');
        renderChat();
        expect(await screen.findByText('Server is down')).toBeInTheDocument();
        await waitFor(() => expect(screen.getByRole('textbox')).toHaveValue('quiet flat in Yerevan'));
        expect(ApiService.sendChatMessageStream).not.toHaveBeenCalled();
    });
});

describe('new conversation', () => {
    beforeEach(() => {
        jest.clearAllMocks();
        window.sessionStorage.clear();
        ApiService.getChatConversations.mockResolvedValue({ conversationList: [{ id: 7, title: 'Old chat' }] });
        ApiService.createChatConversation.mockResolvedValue({ conversation: { id: 8, title: 'Fresh chat' } });
    });

    test('opens empty and writable while the old one is still answering', async () => {
        ApiService.getChatMessages.mockImplementation((id) => Promise.resolve({
            chatMessageList: id === 7 ? [{ id: 1, role: 'USER', content: 'old message' }] : []
        }));
        let finish;
        let writeDelta;
        ApiService.sendChatMessageStream.mockImplementation((id, text, onDelta) => {
            writeDelta = onDelta;
            return new Promise((resolve) => { finish = resolve; });
        });
        renderChat();
        expect(await screen.findByText('old message')).toBeInTheDocument();

        fireEvent.change(screen.getByRole('textbox'), { target: { value: 'flat in Gyumri' } });
        fireEvent.click(screen.getByRole('button', { name: 'Send' }));
        await waitFor(() => expect(screen.getByRole('textbox')).toBeDisabled());

        fireEvent.click(screen.getByRole('button', { name: 'New conversation' }));
        await waitFor(() => expect(screen.queryByText('old message')).not.toBeInTheDocument());
        expect(screen.getByRole('textbox')).toBeEnabled();

        act(() => writeDelta('late answer for the old chat'));
        await act(async () => finish({ id: 3, role: 'ASSISTANT', content: 'late answer for the old chat' }));
        expect(screen.queryByText('late answer for the old chat')).not.toBeInTheDocument();
        expect(screen.queryByText('flat in Gyumri')).not.toBeInTheDocument();
        expect(screen.getByRole('textbox')).toBeEnabled();
    });

    test('a late answer for the old conversation does not replace the new one', async () => {
        let releaseOld;
        ApiService.getChatMessages.mockImplementation((id) => (id === 7
            ? new Promise((resolve) => { releaseOld = () => resolve({ chatMessageList: [{ id: 1, role: 'USER', content: 'old message' }] }); })
            : Promise.resolve({ chatMessageList: [] })));
        renderChat();
        await waitFor(() => expect(ApiService.getChatMessages).toHaveBeenCalledWith(7, 0, 50));

        fireEvent.click(screen.getByRole('button', { name: 'New conversation' }));
        await waitFor(() => expect(ApiService.getChatMessages).toHaveBeenCalledWith(8, 0, 50));
        await act(async () => releaseOld());

        expect(screen.queryByText('old message')).not.toBeInTheDocument();
        expect(screen.getByRole('textbox')).toBeEnabled();
    });

    test('the conversation passed by the widget opens instead of the latest one', async () => {
        ApiService.getChatConversations.mockResolvedValue({ conversationList: [{ id: 9, title: 'Latest' }, { id: 7, title: 'Widget chat' }] });
        ApiService.getChatMessages.mockImplementation((id) => Promise.resolve({
            chatMessageList: [{ id, role: 'USER', content: `message of ${id}` }]
        }));
        render(
            <MemoryRouter initialEntries={[{ pathname: '/chat', state: { conversationId: 7 } }]}>
                <ChatPage />
            </MemoryRouter>
        );
        expect(await screen.findByText('message of 7')).toBeInTheDocument();
        expect(screen.queryByText('message of 9')).not.toBeInTheDocument();
    });
});
