export const REJECT_NOTE_MAX = 500;

export function normalizeRejectNote(note) {
    const trimmed = String(note || '').trim();
    if (!trimmed) {
        return '';
    }
    return trimmed.slice(0, REJECT_NOTE_MAX);
}

export function rejectNoteReady(note) {
    return normalizeRejectNote(note).length > 0;
}
