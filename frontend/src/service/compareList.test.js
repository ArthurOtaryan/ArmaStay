import { bestIndexes, clearCompare, compareIds, COMPARE_MAX, isCompared, overallWinner, toggleCompare } from './compareList';

afterEach(() => localStorage.clear());

test('adds, removes and caps the list', () => {
    expect(toggleCompare(5)).toBe(true);
    expect(isCompared(5)).toBe(true);
    toggleCompare(6);
    toggleCompare(7);
    expect(compareIds()).toHaveLength(COMPARE_MAX);
    expect(toggleCompare(8)).toBe(false);
    toggleCompare(6);
    expect(compareIds()).toEqual([5, 7]);
    clearCompare();
    expect(compareIds()).toEqual([]);
});

test('ignores broken storage', () => {
    localStorage.setItem('armastay-compare', 'not json');
    expect(compareIds()).toEqual([]);
});

test('finds the best value per row', () => {
    expect(bestIndexes([120, 80, 95], 'min')).toEqual([1]);
    expect(bestIndexes([4.5, null, 4.9], 'max')).toEqual([2]);
    expect(bestIndexes([3, 3], 'max')).toEqual([]);
    expect(bestIndexes([null, 5], 'max')).toEqual([]);
});

test('names the listing that wins most rows', () => {
    expect(overallWinner([[1], [1], [0]], 2)).toBe(1);
    expect(overallWinner([[1], [0]], 2)).toBeNull();
    expect(overallWinner([[0]], 1)).toBeNull();
});
