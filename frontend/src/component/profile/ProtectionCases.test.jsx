import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import ProtectionCases, { daysLeft } from './ProtectionCases';
import ApiService from '../../service/ApiService';
import { UiLocaleProvider } from '../../context/UiLocaleContext';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: {
        getMyProtectionCases: jest.fn(),
        getHostProtectionCases: jest.fn(),
        chooseProtection: jest.fn()
    }
}));

jest.mock('../../context/FxRatesContext', () => ({
    useMoney: () => ({ formatMoney: (value) => `$${value}` })
}));

const iso = (offsetDays) => {
    const date = new Date();
    date.setDate(date.getDate() + offsetDays);
    const pad = (n) => String(n).padStart(2, '0');
    return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
};

const offered = {
    id: 7,
    bookingCode: 'ABC123',
    eventTitle: 'Demo: Yerevan Jazz',
    kind: 'RESCHEDULED',
    status: 'OFFERED',
    options: ['MOVE', 'REFUND'],
    eventStartsOn: '2026-12-12',
    newCheckIn: '2026-12-11',
    newCheckOut: '2026-12-13',
    decideBy: iso(3)
};

const renderIt = (props = {}) => render(
    <UiLocaleProvider>
        <ProtectionCases {...props} />
    </UiLocaleProvider>
);

describe('event protection cases', () => {
    test('daysLeft counts whole days and never goes negative', () => {
        const now = new Date(2026, 10, 25, 18, 0);
        expect(daysLeft('2026-11-28', now)).toBe(3);
        expect(daysLeft('2026-11-25', now)).toBe(0);
        expect(daysLeft('2026-11-20', now)).toBe(0);
        expect(daysLeft(null, now)).toBe(0);
    });

    test('guest sees the offer with a countdown and chooses to move', async () => {
        ApiService.getMyProtectionCases.mockResolvedValue({ data: [offered] });
        ApiService.chooseProtection.mockResolvedValue({ statusCode: 200 });
        renderIt();

        const move = await screen.findByRole('button', { name: /2026-12-11 — 2026-12-13/ });
        expect(screen.getByText(/ABC123/)).toBeInTheDocument();
        expect(screen.getByText(/⏳/).textContent).toMatch(/3/);
        fireEvent.click(move);

        await waitFor(() => expect(ApiService.chooseProtection).toHaveBeenCalledWith(7, 'MOVE'));
        await waitFor(() => expect(ApiService.getMyProtectionCases).toHaveBeenCalledTimes(2));
    });

    test('dates taken meanwhile → explains that a refund is still possible', async () => {
        ApiService.getMyProtectionCases.mockResolvedValue({ data: [offered] });
        ApiService.chooseProtection.mockRejectedValue({ response: { status: 409 } });
        renderIt();

        fireEvent.click(await screen.findByRole('button', { name: /2026-12-11 — 2026-12-13/ }));
        expect(await screen.findByRole('status')).toBeInTheDocument();
        expect(screen.getByRole('status').textContent.length).toBeGreaterThan(10);
    });

    test('host sees the same case read-only', async () => {
        ApiService.getHostProtectionCases.mockResolvedValue({ data: [offered] });
        renderIt({ host: true });

        expect(await screen.findByText(/ABC123/)).toBeInTheDocument();
        expect(screen.queryByRole('button')).not.toBeInTheDocument();
        expect(ApiService.getMyProtectionCases).not.toHaveBeenCalled();
    });

    test('finished case shows the result with the refunded amount', async () => {
        ApiService.getMyProtectionCases.mockResolvedValue({ data: [{ ...offered, kind: 'CANCELLED', status: 'RESOLVED_REFUND', refundAmount: 200 }] });
        renderIt();

        expect(await screen.findByText(/\$200/)).toBeInTheDocument();
        expect(screen.queryByRole('button')).not.toBeInTheDocument();
    });

    test('no cases → renders nothing', async () => {
        ApiService.getMyProtectionCases.mockResolvedValue({ data: [] });
        const { container } = renderIt();
        await waitFor(() => expect(ApiService.getMyProtectionCases).toHaveBeenCalled());
        expect(container).toBeEmptyDOMElement();
    });
});
