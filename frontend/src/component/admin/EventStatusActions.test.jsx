import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import EventStatusActions from './EventStatusActions';
import ApiService from '../../service/ApiService';
import { UiLocaleProvider } from '../../context/UiLocaleContext';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: {
        getEventProtectionImpact: jest.fn(),
        cancelEvent: jest.fn(),
        rescheduleEvent: jest.fn()
    }
}));

const approved = { id: 5, title: 'Demo: Yerevan Jazz', status: 'APPROVED' };

const renderIt = (event, onDone = jest.fn(), onError = jest.fn()) => {
    render(
        <UiLocaleProvider>
            <EventStatusActions event={event} onDone={onDone} onError={onError} />
        </UiLocaleProvider>
    );
    return { onDone, onError };
};

const buttons = () => screen.getAllByRole('button');

describe('admin event status actions', () => {
    beforeEach(() => {
        ApiService.getEventProtectionImpact.mockResolvedValue({ data: { bookings: 4, protected: 3, unprotected: 1 } });
        ApiService.cancelEvent.mockResolvedValue({ statusCode: 200 });
        ApiService.rescheduleEvent.mockResolvedValue({ statusCode: 200 });
    });

    test('cancel: shows the impact and requires a reason', async () => {
        const { onDone } = renderIt(approved);
        fireEvent.click(buttons()[1]);

        expect(await screen.findByText(/4.*3.*1/)).toBeInTheDocument();
        const confirm = buttons()[0];
        expect(confirm).toBeDisabled();

        fireEvent.change(screen.getByRole('textbox'), { target: { value: 'venue closed' } });
        expect(confirm).not.toBeDisabled();
        fireEvent.click(confirm);

        await waitFor(() => expect(ApiService.cancelEvent).toHaveBeenCalledWith(5, 'venue closed'));
        await waitFor(() => expect(onDone).toHaveBeenCalled());
    });

    test('reschedule: needs a new start date as well as a reason', async () => {
        const { container } = render(
            <UiLocaleProvider>
                <EventStatusActions event={approved} onDone={jest.fn()} onError={jest.fn()} />
            </UiLocaleProvider>
        );
        fireEvent.click(buttons()[0]);
        await screen.findByText(/4.*3.*1/);

        fireEvent.change(screen.getByRole('textbox'), { target: { value: 'moved by organiser' } });
        const confirm = buttons()[0];
        expect(confirm).toBeDisabled();

        const [start, end] = container.querySelectorAll('input[type="date"]');
        fireEvent.change(start, { target: { value: '2026-12-12' } });
        fireEvent.change(end, { target: { value: '2026-12-13' } });
        fireEvent.click(confirm);

        await waitFor(() => expect(ApiService.rescheduleEvent).toHaveBeenCalledWith(5, '2026-12-12', '2026-12-13', 'moved by organiser'));
    });

    test('server error is passed to the page', async () => {
        ApiService.cancelEvent.mockRejectedValue({ response: { data: { message: 'already cancelled' } } });
        const { onError } = renderIt(approved);
        fireEvent.click(buttons()[1]);
        await screen.findByText(/4.*3.*1/);
        fireEvent.change(screen.getByRole('textbox'), { target: { value: 'x' } });
        fireEvent.click(buttons()[0]);
        await waitFor(() => expect(onError).toHaveBeenCalledWith('already cancelled'));
    });

    test('pending or cancelled events have no such buttons', () => {
        renderIt({ ...approved, status: 'CANCELLED' });
        expect(screen.queryByRole('button')).not.toBeInTheDocument();
    });
});
