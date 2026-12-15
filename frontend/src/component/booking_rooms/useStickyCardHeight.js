import { useEffect } from 'react';

/** Keeps --booking-card-h equal to the card's height, so the styles can stick a tall card by its bottom edge. */
export default function useStickyCardHeight(ref, ready) {
    useEffect(() => {
        const card = ref.current;
        if (!ready || !card || typeof window.ResizeObserver !== 'function') {
            return undefined;
        }
        const observer = new window.ResizeObserver(() => {
            card.style.setProperty('--booking-card-h', `${card.offsetHeight}px`);
        });
        observer.observe(card);
        return () => observer.disconnect();
    }, [ref, ready]);
}
