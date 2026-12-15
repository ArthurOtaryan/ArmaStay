import { CHAT_DRAFT_MAX, CHAT_DRAFT_TTL_MS, saveChatDraft, takeChatDraft } from './chatDraft';

describe('chat draft from the home page', () => {
    beforeEach(() => window.sessionStorage.clear());

    test('is used once', () => {
        saveChatDraft('  quiet flat in Yerevan ');
        expect(takeChatDraft()).toBe('quiet flat in Yerevan');
        expect(takeChatDraft()).toBeNull();
    });

    test('an old, empty, too long or damaged draft is dropped', () => {
        window.sessionStorage.setItem('chatDraft', JSON.stringify({ text: 'x', at: Date.now() - CHAT_DRAFT_TTL_MS - 1 }));
        expect(takeChatDraft()).toBeNull();
        saveChatDraft('   ');
        expect(takeChatDraft()).toBeNull();
        saveChatDraft('x'.repeat(CHAT_DRAFT_MAX + 1));
        expect(takeChatDraft()).toBeNull();
        window.sessionStorage.setItem('chatDraft', '{broken');
        expect(takeChatDraft()).toBeNull();
        expect(window.sessionStorage.getItem('chatDraft')).toBeNull();
    });
});
