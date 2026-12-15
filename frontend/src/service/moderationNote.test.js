import { normalizeRejectNote, rejectNoteReady, REJECT_NOTE_MAX } from './moderationNote';

describe('moderation note', () => {
    test('blank notes are not ready to reject', () => {
        expect(rejectNoteReady('')).toBe(false);
        expect(rejectNoteReady('   ')).toBe(false);
        expect(normalizeRejectNote('  Photos are stock  ')).toBe('Photos are stock');
    });

    test('caps length at 500 characters', () => {
        const longNote = 'x'.repeat(REJECT_NOTE_MAX + 20);
        expect(normalizeRejectNote(longNote).length).toBe(REJECT_NOTE_MAX);
        expect(rejectNoteReady('Need a real address')).toBe(true);
    });
});
