import { useState } from 'react';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import EventLinkChoice from './EventLinkChoice';
import ApiService from '../../service/ApiService';
import { UiLocaleProvider } from '../../context/UiLocaleContext';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: { getLinkableEvents: jest.fn() }
}));

const IN = new Date(2026, 11, 10);
const OUT = new Date(2026, 11, 12);
let lastValue;

const Harness = ({ preferred, checkIn = IN }) => {
    const [value, setValue] = useState(null);
    lastValue = value;
    return (
        <UiLocaleProvider>
            <EventLinkChoice roomId="9" checkInDate={checkIn} checkOutDate={OUT} preferredEventId={preferred} value={value} onChange={setValue} />
        </UiLocaleProvider>
    );
};

describe('link the booking to an event (EVP-2)', () => {
    beforeEach(() => {
        jest.clearAllMocks();
        lastValue = undefined;
    });

    test('the event from the link is ticked in advance and the guest can untick it', async () => {
        ApiService.getLinkableEvents.mockResolvedValue({
            eventList: [
                { id: 5, title: 'Opera Gala', startsOn: '2026-12-10', endsOn: '2026-12-10', status: 'APPROVED' },
                { id: 6, title: 'Rock Night', startsOn: '2026-12-11', endsOn: '2026-12-12', status: 'RESCHEDULED' }
            ],
            data: { eventProtection: true }
        });
        render(<Harness preferred="5" />);

        const opera = await screen.findByRole('checkbox', { name: /Opera Gala/ });
        await waitFor(() => expect(opera).toBeChecked());
        expect(lastValue).toBe(5);
        expect(ApiService.getLinkableEvents).toHaveBeenCalledWith('9', '2026-12-10', '2026-12-12');
        expect(screen.getByText(/rescheduled/)).toBeInTheDocument();
        expect(screen.getByText(/Event protection: if the event is cancelled you get a full refund/)).toBeInTheDocument();

        fireEvent.click(opera);
        expect(opera).not.toBeChecked();
        expect(lastValue).toBe(null);
        fireEvent.click(screen.getByRole('checkbox', { name: /Rock Night/ }));
        expect(lastValue).toBe(6);
    });

    test('without protection the guest is told the usual policy applies; an unknown link ticks nothing', async () => {
        ApiService.getLinkableEvents.mockResolvedValue({
            eventList: [{ id: 5, title: 'Opera Gala', startsOn: '2026-12-10', endsOn: '2026-12-10', status: 'APPROVED' }],
            data: { eventProtection: false }
        });
        render(<Harness preferred="77" />);
        expect(await screen.findByText(/no event protection/)).toBeInTheDocument();
        expect(screen.getByRole('checkbox', { name: /Opera Gala/ })).not.toBeChecked();
        expect(lastValue).toBe(null);
    });

    test('a failure warns that protection needs a linked event, and Retry loads the events', async () => {
        ApiService.getLinkableEvents.mockRejectedValueOnce(new Error('down'));
        ApiService.getLinkableEvents.mockResolvedValueOnce({
            eventList: [{ id: 5, title: 'Opera Gala', startsOn: '2026-12-10', endsOn: '2026-12-10', status: 'APPROVED' }],
            data: { eventProtection: true }
        });
        render(<Harness preferred="5" />);
        expect(await screen.findByText(/Without a linked event, event protection does not apply/)).toBeInTheDocument();
        screen.getByRole('button', { name: 'Retry' }).click();
        expect(await screen.findByRole('checkbox', { name: /Opera Gala/ })).toBeChecked();
        expect(lastValue).toBe(5);
    });

    test('no matching events or no dates: nothing is shown', async () => {
        ApiService.getLinkableEvents.mockResolvedValue({ eventList: [], data: { eventProtection: true } });
        const { container } = render(<Harness preferred="5" />);
        await waitFor(() => expect(ApiService.getLinkableEvents).toHaveBeenCalled());
        expect(container).toBeEmptyDOMElement();

        ApiService.getLinkableEvents.mockClear();
        const noDates = render(<Harness preferred="5" checkIn={null} />);
        expect(noDates.container).toBeEmptyDOMElement();
        expect(ApiService.getLinkableEvents).not.toHaveBeenCalled();
    });
});
