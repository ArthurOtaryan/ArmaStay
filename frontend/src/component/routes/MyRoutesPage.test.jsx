import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import MyRoutesPage, { failureCopy } from './MyRoutesPage';
import ApiService from '../../service/ApiService';
import { UiLocaleProvider } from '../../context/UiLocaleContext';
import { COPY } from '../../constants/uiCopy';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: { getMyRoutes: jest.fn(), routeCancelQuote: jest.fn(), cancelRoute: jest.fn() }
}));

jest.mock('../../context/FxRatesContext', () => ({
    useMoney: () => ({ formatMoney: (value) => `$${Number(value).toFixed(0)}` })
}));

const leg = (seq) => ({
    seq, place: 'Yerevan', title: `Stay ${seq}`, roomId: seq, status: 'CONFIRMED', priceTotal: 100,
    checkIn: '2027-05-10', checkOut: '2027-05-12'
});

test('a failure reason is translated, an unknown one is shown as it is', () => {
    const [copy, leg] = failureCopy('Leg 2: Room not Available for selected date range');
    expect(copy.ru(leg)).toBe('Остановку 2 забронировать не удалось, весь маршрут отменён.');
    expect(failureCopy('Payment did not arrive in time')).toEqual([COPY.routes.notPaidInTime]);
    expect(failureCopy('Something else')).toBeNull();
    expect(failureCopy(null)).toBeNull();
});

test('a cancellation names the stays from its quote, so a repeated click cannot cancel the next one', async () => {
    ApiService.getMyRoutes.mockResolvedValue({ data: [{ id: 7, status: 'CONFIRMED', totalPrice: 200, legs: [leg(1), leg(2)] }] });
    ApiService.routeCancelQuote.mockResolvedValue({ data: { refund: 100, legs: [{ seq: 1 }] } });
    ApiService.cancelRoute.mockResolvedValue({ data: { refund: 100 } });
    render(<MemoryRouter><UiLocaleProvider><MyRoutesPage /></UiLocaleProvider></MemoryRouter>);

    fireEvent.click(await screen.findByRole('button', { name: COPY.routes.cancelFirst.en }));
    fireEvent.click(await screen.findByRole('button', { name: COPY.routes.confirmCancel.en }));
    await waitFor(() => expect(ApiService.cancelRoute).toHaveBeenCalledWith(7, 'FIRST', [1]));
});
