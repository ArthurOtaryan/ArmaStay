import { HOME_HIGHLIGHTS, homeHighlightsText } from './homeHighlights';

describe('honest home copy', () => {
    const text = homeHighlightsText().toLowerCase();

    test('names Armenia, hotel rooms, houses, map, AI, and Stripe', () => {
        expect(text).toMatch(/armenia/);
        expect(text).toMatch(/hotel room/);
        expect(text).toMatch(/house/);
        expect(text).toMatch(/map/);
        expect(text).toMatch(/ai assistant|in-app chat/);
        expect(text).toMatch(/stripe/);
        expect(text).toMatch(/test units \/ stripe usd/);
        expect(HOME_HIGHLIGHTS.some((item) => item.to === '/map')).toBe(true);
        expect(HOME_HIGHLIGHTS.some((item) => item.to === '/rooms')).toBe(true);
    });

    test('does not promise PayPal, bank transfer, or 24/7 support', () => {
        expect(text).not.toMatch(/paypal/);
        expect(text).not.toMatch(/bank transfer/);
        expect(text).not.toMatch(/idram/);
        expect(HOME_HIGHLIGHTS.map((item) => item.title.en).join(' ')).not.toMatch(/24\/7/i);
        expect(text).toMatch(/not 24\/7 human support/);
    });
});
