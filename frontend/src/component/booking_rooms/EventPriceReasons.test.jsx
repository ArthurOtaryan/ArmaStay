import { render, screen } from '@testing-library/react';
import { UiLocaleProvider } from '../../context/UiLocaleContext';
import EventPriceReasons, { eventExtra, eventTitles } from './EventPriceReasons';

test('each night shows the usual price, the event price, the percent and the event', () => {
    render(<EventPriceReasons reasons={[
        { date: '2026-12-30', basePrice: 100, price: 130, percent: 30, eventTitle: 'New Year Gala in Hurghada' },
        { date: '2026-12-31', basePrice: 100, price: 125.5, percent: 25, eventTitle: null }
    ]} />);
    const [first, second] = screen.getAllByRole('listitem');
    expect(first).toHaveTextContent('2026-12-30: 100.00 USD → 130.00 USD (+30%) — New Year Gala in Hurghada');
    expect(second).toHaveTextContent('2026-12-31: 100.00 USD → 125.50 USD (+25%)');
    expect(second).not.toHaveTextContent('—');
});

test('prices use the currency of the page, like the total', () => {
    window.localStorage.setItem('hb-ui-locale', 'ru');
    render(<UiLocaleProvider><EventPriceReasons reasons={[
        { date: '2026-12-30', basePrice: 100, price: 130, percent: 30, eventTitle: 'Gala' }
    ]} /></UiLocaleProvider>);
    expect(screen.getByRole('listitem').textContent).toMatch(/₽ → .*₽/);
    expect(screen.getByRole('listitem')).not.toHaveTextContent('$');
    window.localStorage.clear();
});

test('the extra is counted in cents and each event is named once', () => {
    const night = { basePrice: 82, price: 98.4, eventTitle: 'Gala' };
    expect(eventExtra([night, night, night])).toBe(49.2);
    expect(eventTitles([night, night, { ...night, eventTitle: null }])).toBe('Gala');
});

test('nothing is shown without an accepted event price', () => {
    const { container } = render(<EventPriceReasons reasons={[]} />);
    expect(container).toBeEmptyDOMElement();
});
