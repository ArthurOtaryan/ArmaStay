import { render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import ComparePage from './ComparePage';
import ApiService from '../../service/ApiService';
import { UiLocaleProvider } from '../../context/UiLocaleContext';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: { getRoomById: jest.fn(), getRoomReviews: jest.fn(), getHonesty: jest.fn(), isAdmin: jest.fn(), isLandlord: jest.fn() }
}));

const room = (id, price, policy, extra = {}) => ({ id, roomPrice: price, cancellationPolicy: policy, city: 'Yerevan', hotelName: `Stay ${id}`, propertyKind: 'HOUSE', maxAdults: 2, amenities: [], ...extra });

const renderPage = () => render(<UiLocaleProvider><MemoryRouter><ComparePage /></MemoryRouter></UiLocaleProvider>);

afterEach(() => localStorage.clear());

test('shows an empty state with a way back to search', () => {
    renderPage();
    expect(screen.getByText(/Nothing to compare yet/)).toBeInTheDocument();
});

test('marks the cheaper, better rated place as the overall winner', async () => {
    localStorage.setItem('armastay-compare', JSON.stringify([1, 2]));
    ApiService.getRoomById.mockImplementation((id) => Promise.resolve({ room: id === 1 ? room(1, 100, 'STRICT') : room(2, 60, 'FLEXIBLE', { eventProtection: true }) }));
    ApiService.getRoomReviews.mockImplementation((id) => Promise.resolve({ reviewList: id === 1 ? [{ rating: 3 }] : [{ rating: 5 }, { rating: 4 }] }));
    ApiService.getHonesty.mockImplementation((id) => Promise.resolve({ data: {
        honestyIndex: id === 1 ? 55 : 90,
        confirmed: [{}],
        contradicted: id === 1 ? [{}, {}] : []
    } }));

    renderPage();

    await waitFor(() => expect(screen.getByText('Stay 2')).toBeInTheDocument());
    expect(screen.getByText(/Best overall/).closest('th')).toHaveTextContent('Stay 2');
    expect(screen.getByText('90 / 100').closest('td')).toHaveClass('compare-best');
    expect(screen.getByText('55 / 100').closest('td')).not.toHaveClass('compare-best');
    expect(screen.getByText('⚠ 2').closest('td')).not.toHaveClass('compare-best');
    expect(screen.getByText('⚠ 0').closest('td')).toHaveClass('compare-best');
});
