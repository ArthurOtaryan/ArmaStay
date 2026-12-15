import { formatPersonName } from './userName';

describe('formatPersonName', () => {
    test('joins first and last name', () => {
        expect(formatPersonName({ firstName: 'Ada', lastName: 'Khachatryan' })).toBe('Ada Khachatryan');
    });

    test('ignores missing name field from backend UserDTO', () => {
        expect(formatPersonName({ name: 'ignored', firstName: 'Ada', lastName: 'K' })).toBe('Ada K');
        expect(formatPersonName({ name: 'legacy' })).toBe('');
    });
});
