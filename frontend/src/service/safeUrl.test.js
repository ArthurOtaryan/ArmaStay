import { safeHref } from './safeUrl';

test('keeps http and https links', () => {
    expect(safeHref('https://tkt.am/event/1')).toBe('https://tkt.am/event/1');
    expect(safeHref(' http://example.com ')).toBe('http://example.com');
});

test('drops script, data and odd values', () => {
    expect(safeHref('javascript:alert(1)')).toBeUndefined();
    expect(safeHref('JaVaScRiPt:alert(1)')).toBeUndefined();
    expect(safeHref('data:text/html,<script>1</script>')).toBeUndefined();
    expect(safeHref('//evil.example')).toBeUndefined();
    expect(safeHref('')).toBeUndefined();
    expect(safeHref(null)).toBeUndefined();
});
