import {
    clearPendingCheckout,
    createCheckoutOnce,
    pendingCheckoutId,
    rememberPendingCheckout,
    resetCheckoutHoldForTests,
    scheduleReleaseIfPaymentPageClosed,
    trackPaymentPage
} from './checkoutHold';
import ApiService from './ApiService';

jest.mock('./ApiService', () => ({
    __esModule: true,
    default: {
        BASE_URL: 'http://localhost:4040',
        isAuthenticated: jest.fn(() => true),
        getHeader: jest.fn(() => ({ 'X-Requested-With': 'ArmaStay', 'Content-Type': 'application/json' })),
        abandonCheckout: jest.fn(() => Promise.resolve({ statusCode: 200 }))
    }
}));

describe('checkoutHold', () => {
    beforeEach(() => {
        sessionStorage.clear();
        ApiService.isAuthenticated.mockReturnValue(true);
        ApiService.getHeader.mockReturnValue({ 'X-Requested-With': 'ArmaStay' });
        ApiService.abandonCheckout.mockClear();
        jest.useFakeTimers();
    });

    afterEach(() => {
        jest.useRealTimers();
        resetCheckoutHoldForTests();
        sessionStorage.clear();
        localStorage.clear();
    });

    test('remembers and clears the unpaid checkout id', () => {
        rememberPendingCheckout(42);
        expect(pendingCheckoutId()).toBe(42);
        clearPendingCheckout();
        expect(pendingCheckoutId()).toBeNull();
    });

    test('does not abandon while payment page remounts', async () => {
        rememberPendingCheckout(7);
        const untrack = trackPaymentPage();
        scheduleReleaseIfPaymentPageClosed();
        untrack();
        const remount = trackPaymentPage();
        jest.advanceTimersByTime(500);
        await Promise.resolve();
        expect(ApiService.abandonCheckout).not.toHaveBeenCalled();
        remount();
    });

    test('abandons unpaid checkout after the payment page really closed', async () => {
        rememberPendingCheckout(7);
        const untrack = trackPaymentPage();
        untrack();
        scheduleReleaseIfPaymentPageClosed();
        jest.advanceTimersByTime(500);
        await Promise.resolve();
        expect(ApiService.abandonCheckout).toHaveBeenCalledWith(7);
        expect(pendingCheckoutId()).toBeNull();
    });

    test('createCheckoutOnce sends one request for the same stay', async () => {
        const createFn = jest.fn(() => Promise.resolve({ statusCode: 200 }));
        const stay = {
            roomId: 1,
            checkInDate: '2026-10-10',
            checkOutDate: '2026-10-12',
            numOfAdults: 2,
            numOfChildren: 0
        };
        const first = createCheckoutOnce(stay, createFn);
        const second = createCheckoutOnce(stay, createFn);
        await Promise.all([first, second]);
        expect(createFn).toHaveBeenCalledTimes(1);
    });
});
