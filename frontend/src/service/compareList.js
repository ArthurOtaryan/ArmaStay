// Up to three listings the guest wants to see side by side. Kept in this browser only.
export const COMPARE_KEY = 'armastay-compare';
export const COMPARE_MAX = 3;
export const COMPARE_EVENT = 'armastay-compare-changed';

export function compareIds() {
    try {
        const ids = JSON.parse(localStorage.getItem(COMPARE_KEY) || '[]');
        return Array.isArray(ids) ? ids.map(Number).filter((id) => Number.isInteger(id) && id > 0).slice(0, COMPARE_MAX) : [];
    } catch (e) {
        return [];
    }
}

function save(ids) {
    localStorage.setItem(COMPARE_KEY, JSON.stringify(ids));
    window.dispatchEvent(new Event(COMPARE_EVENT));
}

export function isCompared(roomId) {
    return compareIds().includes(Number(roomId));
}

/** Adds or removes a listing. Returns false when the list is already full and nothing changed. */
export function toggleCompare(roomId) {
    const id = Number(roomId);
    const ids = compareIds();
    if (ids.includes(id)) {
        save(ids.filter((item) => item !== id));
        return true;
    }
    if (ids.length >= COMPARE_MAX) {
        return false;
    }
    save([...ids, id]);
    return true;
}

export function clearCompare() {
    save([]);
}

/**
 * Which value wins in each row: the lowest price and deposit, the highest rating and honesty, the most
 * flexible cancellation. Null values never win; a row where all values are equal has no winner.
 */
export const POLICY_RANK = { FLEXIBLE: 3, MODERATE: 2, STRICT: 1 };

export function bestIndexes(values, direction) {
    const scored = values.map((value, index) => ({ value, index })).filter((item) => item.value !== null && item.value !== undefined && !Number.isNaN(item.value));
    if (scored.length < 2) return [];
    const pick = direction === 'min' ? Math.min : Math.max;
    const best = pick(...scored.map((item) => item.value));
    const winners = scored.filter((item) => item.value === best).map((item) => item.index);
    return winners.length === scored.length ? [] : winners;
}

/** The listing that wins most rows; null on a tie or with fewer than two listings. */
export function overallWinner(rowWinners, count) {
    if (count < 2) return null;
    const wins = Array(count).fill(0);
    rowWinners.forEach((winners) => winners.forEach((index) => { wins[index] += 1; }));
    const top = Math.max(...wins);
    if (top === 0) return null;
    const leaders = wins.map((value, index) => (value === top ? index : -1)).filter((index) => index >= 0);
    return leaders.length === 1 ? leaders[0] : null;
}
