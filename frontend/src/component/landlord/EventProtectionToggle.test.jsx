import { useState } from 'react';
import { fireEvent, render, screen } from '@testing-library/react';
import EventProtectionToggle from './EventProtectionToggle';
import ApiService from '../../service/ApiService';
import { UiLocaleProvider } from '../../context/UiLocaleContext';
import { buildRoomSearchQuery } from '../../service/roomSearchQuery';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: {
        setLandlordEventProtection: jest.fn(),
        apiErrorMessage: jest.fn((error, fallback) => fallback)
    }
}));

const Harness = () => {
    const [enabled, setEnabled] = useState(false);
    return (
        <UiLocaleProvider>
            <EventProtectionToggle roomId="8" enabled={enabled} onChange={setEnabled} />
        </UiLocaleProvider>
    );
};

describe('host consent to event protection (EVP-3)', () => {
    beforeEach(() => jest.clearAllMocks());

    test('shows the rules, saves at once and says the listing stays published', async () => {
        ApiService.setLandlordEventProtection.mockResolvedValue({ statusCode: 200, room: { eventProtection: true } });
        render(<Harness />);

        expect(screen.getByText(/full refund, whatever the cancellation policy says/)).toBeInTheDocument();
        expect(screen.getByText(/a lower price is refunded, a higher one is not charged/)).toBeInTheDocument();
        const toggle = screen.getByRole('checkbox', { name: /Event protection/ });
        fireEvent.click(toggle);

        expect(await screen.findByText('Saved. The listing stays published.')).toBeInTheDocument();
        expect(ApiService.setLandlordEventProtection).toHaveBeenCalledWith('8', true);
        expect(toggle).toBeChecked();
    });

    test('a failed save leaves the switch as it was', async () => {
        ApiService.setLandlordEventProtection.mockRejectedValue(new Error('down'));
        ApiService.apiErrorMessage.mockImplementation((error, fallback) => fallback); // CRA resets mocks between tests
        render(<Harness />);
        const toggle = screen.getByRole('checkbox', { name: /Event protection/ });
        fireEvent.click(toggle);
        expect(await screen.findByText('Could not save event protection.')).toBeInTheDocument();
        expect(toggle).not.toBeChecked();
    });

    test('the search filter adds eventProtection=true only when ticked', () => {
        expect(buildRoomSearchQuery({ city: 'Yerevan', eventProtection: true }).eventProtection).toBe(true);
        expect(buildRoomSearchQuery({ city: 'Yerevan' }).eventProtection).toBeUndefined();
    });
});
