import { render, screen, waitFor } from '@testing-library/react';
import StayDemandNotice, { isoDay } from './StayDemandNotice';
import ApiService from '../../service/ApiService';
import { UiLocaleProvider } from '../../context/UiLocaleContext';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: {
        getRoomDemand: jest.fn()
    }
}));

const checkIn = new Date(2026, 10, 27);
const checkOut = new Date(2026, 10, 29);

const renderNotice = () => render(
    <UiLocaleProvider>
        <StayDemandNotice roomId="5" checkInDate={checkIn} checkOutDate={checkOut} />
    </UiLocaleProvider>
);

describe('stay demand notice', () => {
    beforeEach(() => jest.clearAllMocks());

    test('names the event, its source and calmer dates when an approved event raises demand', async () => {
        ApiService.getRoomDemand.mockResolvedValue({
            data: {
                level: 'HIGH',
                nights: [{
                    date: '2026-11-28',
                    level: 'HIGH',
                    events: [{ id: 1, title: 'Rock Night', startsOn: '2026-11-28', venueName: 'Opera', city: 'Yerevan', sourceUrl: 'https://tkt.am/e/1' }]
                }],
                calmerDates: [{ checkIn: '2026-11-30', checkOut: '2026-12-02', level: 'NONE' },
                    { checkIn: '2026-11-28', checkOut: '2026-11-30', level: 'ELEVATED' }]
            }
        });

        renderNotice();

        expect(await screen.findByText(/Rock Night \(2026-11-28, Opera\)/)).toBeInTheDocument();
        expect(ApiService.getRoomDemand).toHaveBeenCalledWith('5', '2026-11-27', '2026-11-29');
        expect(screen.getByText(/prices may rise/)).toBeInTheDocument();
        expect(screen.getByRole('link', { name: 'Rock Night' })).toHaveAttribute('href', 'https://tkt.am/e/1');
        expect(screen.getByText(/2026-11-30 – 2026-12-02/)).toBeInTheDocument();
        expect(screen.queryByText(/2026-11-28 – 2026-11-30/)).not.toBeInTheDocument(); // still has an event night
    });

    test('renders nothing without an event (no invented urgency)', async () => {
        ApiService.getRoomDemand.mockResolvedValue({ data: { level: 'NONE', nights: [], calmerDates: [] } });

        const { container } = renderNotice();

        await waitFor(() => expect(ApiService.getRoomDemand).toHaveBeenCalled());
        expect(container).toBeEmptyDOMElement();
    });

    test('uses the local calendar day, not UTC', () => {
        expect(isoDay(new Date(2026, 0, 1, 0, 30))).toBe('2026-01-01');
    });
});
