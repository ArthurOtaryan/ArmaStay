import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import EventManualForm from './EventManualForm';
import ApiService from '../../service/ApiService';
import { UiLocaleProvider } from '../../context/UiLocaleContext';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: { createEvent: jest.fn() }
}));

test('an admin enters an event by hand without the AI', async () => {
    ApiService.createEvent.mockResolvedValue({ statusCode: 200, event: { id: 5 } });
    const onSaved = jest.fn();
    render(
        <UiLocaleProvider>
            <EventManualForm onSaved={onSaved} onError={jest.fn()} />
        </UiLocaleProvider>
    );

    fireEvent.change(screen.getByPlaceholderText('Title'), { target: { value: 'Sevan Lake Festival' } });
    fireEvent.change(screen.getByLabelText(/Starts/), { target: { value: '2026-12-12' } });
    fireEvent.change(screen.getByPlaceholderText('City or village'), { target: { value: 'Севан' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save for review' }));

    await waitFor(() => expect(onSaved).toHaveBeenCalledWith({ id: 5 }));
    expect(ApiService.createEvent).toHaveBeenCalledWith(expect.objectContaining({
        title: 'Sevan Lake Festival', startsOn: '2026-12-12', endsOn: null, city: 'Севан', popularity: 3
    }));
});
