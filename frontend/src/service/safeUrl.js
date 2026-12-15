// External links come from stored data (events, price reasons). Only http(s) may become an href:
// a "javascript:" or "data:" URL in an <a> runs code in the page that holds the login token.
export function safeHref(value) {
    if (typeof value !== 'string') return undefined;
    const url = value.trim();
    return /^https?:\/\/[^\s]+$/i.test(url) ? url : undefined;
}
