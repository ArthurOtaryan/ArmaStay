/**
 * The request typed on the home page, handed to the chat page (PRD-2). It travels in this tab's session storage, not in
 * the URL: a link from someone else must not be able to send a message. Used once and only for a short time; it
 * survives the sign-in page.
 */
const KEY = 'chatDraft';
export const CHAT_DRAFT_TTL_MS = 30 * 60 * 1000;
export const CHAT_DRAFT_MAX = 2000;

export const saveChatDraft = (text) => {
    try {
        window.sessionStorage.setItem(KEY, JSON.stringify({ text, at: Date.now() }));
    } catch (ignored) {
        /* private mode: the chat opens empty */
    }
};

/** Reads and removes the text; null when there is none, it is too old or damaged. */
export const takeChatDraft = () => {
    try {
        const raw = window.sessionStorage.getItem(KEY);
        window.sessionStorage.removeItem(KEY);
        const draft = JSON.parse(raw);
        const age = Date.now() - draft.at;
        const text = typeof draft.text === 'string' ? draft.text.trim() : '';
        return text && text.length <= CHAT_DRAFT_MAX && age >= 0 && age <= CHAT_DRAFT_TTL_MS ? text : null;
    } catch (ignored) {
        return null;
    }
};
