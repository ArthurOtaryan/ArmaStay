/**
 * "Save this place after I sign in" (FAV-4). Kept only in this browser tab, used once, and only for a short time, so
 * another person who signs in here later does not get someone else's choice in their favorites.
 */
const KEY = 'favoriteIntent';
export const FAVORITE_INTENT_TTL_MS = 30 * 60 * 1000;
export const FAVORITE_NOTICE_EVENT = 'favorites:notice';

export const rememberFavoriteIntent = (roomId, path) => {
    try {
        window.sessionStorage.setItem(KEY, JSON.stringify({ roomId, path, at: Date.now() }));
    } catch (ignored) {
        /* private mode: the guest signs in and taps the heart again */
    }
};

export const clearFavoriteIntent = () => {
    try {
        window.sessionStorage.removeItem(KEY);
    } catch (ignored) {
        /* private mode */
    }
};

/** Reads and removes the intent; null when there is none, it is too old or damaged. Only local paths are accepted. */
export const takeFavoriteIntent = () => {
    let raw = null;
    try {
        raw = window.sessionStorage.getItem(KEY);
    } catch (ignored) {
        return null;
    }
    clearFavoriteIntent();
    try {
        const intent = JSON.parse(raw);
        const age = Date.now() - intent.at;
        if (!Number.isInteger(intent.roomId) || !(age >= 0 && age <= FAVORITE_INTENT_TTL_MS)) {
            return null;
        }
        const local = typeof intent.path === 'string' && /^\/(?![/\\])/.test(intent.path);
        return { roomId: intent.roomId, path: local ? intent.path : null };
    } catch (ignored) {
        return null;
    }
};

export const announceFavorite = (saved) => {
    window.dispatchEvent(new CustomEvent(FAVORITE_NOTICE_EVENT, { detail: { saved } }));
};
