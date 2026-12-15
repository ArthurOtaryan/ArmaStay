import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import AllRoomsPage from './AllRoomsPage';
import ApiService from '../../service/ApiService';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: {
        getCities: jest.fn(),
        getGeoCatalog: jest.fn(),
        getRoomTypes: jest.fn(),
        searchRooms: jest.fn()
    }
}));
jest.mock('../common/RoomResult', () => () => <div>room-list</div>);
jest.mock('../common/Pagination', () => () => null);

const renderRooms = (path = '/rooms') => render(
    <MemoryRouter initialEntries={[path]}>
        <AllRoomsPage />
    </MemoryRouter>
);

const lastSearchQuery = () => {
    const calls = ApiService.searchRooms.mock.calls;
    return calls[calls.length - 1][0];
};

describe('Hotel/House catalog filter', () => {
    beforeEach(() => {
        ApiService.getCities.mockResolvedValue(['Yerevan', 'Sevan']);
        ApiService.getGeoCatalog.mockResolvedValue([
            { name: 'Yerevan', marz: 'Yerevan' },
            { name: 'Sevan', marz: 'Gegharkunik' },
            { name: 'Gyumri', marz: 'Shirak' }
        ]);
        ApiService.getRoomTypes.mockResolvedValue(['Deluxe', 'House']);
        ApiService.searchRooms.mockResolvedValue({
            statusCode: 200,
            roomList: [{ id: 1, hotelName: 'Yerevan Hotel', propertyKind: 'HOTEL' }]
        });
    });

    test('All does not send propertyKind so both kinds stay in the catalog', async () => {
        renderRooms();
        expect(await screen.findByLabelText(/Housing Type/i)).toHaveValue('all');
        await waitFor(() => expect(ApiService.searchRooms).toHaveBeenCalled());
        expect(lastSearchQuery().propertyKind).toBeUndefined();
    });

    test('Hotels filter calls search with propertyKind HOTEL', async () => {
        renderRooms();
        await screen.findByLabelText(/Housing Type/i);
        userEvent.selectOptions(screen.getByLabelText(/Housing Type/i), 'hotels');
        await waitFor(() => expect(lastSearchQuery().propertyKind).toBe('HOTEL'));
    });

    test('Houses filter calls search with propertyKind HOUSE and without roomType', async () => {
        renderRooms();
        await screen.findByLabelText(/Housing Type/i);
        userEvent.selectOptions(screen.getByLabelText(/Housing Type/i), 'homes');
        await waitFor(() => {
            const query = lastSearchQuery();
            expect(query.propertyKind).toBe('HOUSE');
            expect(query.roomType).toBeUndefined();
        });
    });

    test('URL propertyKind=HOUSE opens the Houses filter', async () => {
        renderRooms('/rooms?propertyKind=HOUSE');
        expect(await screen.findByLabelText(/Housing Type/i)).toHaveValue('homes');
        await waitFor(() => expect(lastSearchQuery().propertyKind).toBe('HOUSE'));
    });

    test('Month price is offered only while Houses is selected', async () => {
        renderRooms();
        await screen.findByLabelText(/Housing Type/i);
        expect(screen.queryByRole('button', { name: 'Month' })).not.toBeInTheDocument();

        userEvent.selectOptions(screen.getByLabelText(/Housing Type/i), 'homes');
        expect(await screen.findByRole('button', { name: 'Month' })).toBeInTheDocument();

        userEvent.selectOptions(screen.getByLabelText(/Housing Type/i), 'hotels');
        await waitFor(() => expect(screen.queryByRole('button', { name: 'Month' })).not.toBeInTheDocument());
    });

    test('house month view searches by nightly price divided by 30', async () => {
        renderRooms('/rooms?propertyKind=HOUSE');
        userEvent.click(await screen.findByRole('button', { name: 'Month' }));
        fireEvent.change(screen.getByPlaceholderText('Max USD'), { target: { value: '3000' } });
        await waitFor(() => expect(lastSearchQuery().maxRoomPrice).toBe(100));
        expect(screen.getByText('Month price (USD)')).toBeInTheDocument();
    });

    test('Houses filter hides hotel room type', async () => {
        renderRooms();
        await screen.findByText('Room type');
        userEvent.selectOptions(screen.getByLabelText(/Housing Type/i), 'homes');
        await waitFor(() => expect(screen.queryByText('Room type')).not.toBeInTheDocument());
    });

    test('housing chips send HOUSE without waiting for the sidebar', async () => {
        renderRooms();
        await screen.findByLabelText(/Housing Type/i);
        userEvent.click(screen.getByRole('button', { name: /Houses/i }));
        await waitFor(() => expect(lastSearchQuery().propertyKind).toBe('HOUSE'));
    });

    test('empty catalog shows a clear-filters action', async () => {
        ApiService.searchRooms.mockResolvedValue({ statusCode: 200, roomList: [] });
        renderRooms();
        expect(await screen.findByText('Nothing matched')).toBeInTheDocument();
        expect(screen.getAllByRole('button', { name: /Clear filters/i }).length).toBeGreaterThan(0);
    });

    test('failed catalog load keeps filters and offers retry', async () => {
        ApiService.searchRooms.mockRejectedValue(new Error('network'));
        renderRooms();
        expect(await screen.findByRole('alert')).toBeInTheDocument();
        expect(screen.getByLabelText(/Housing Type/i)).toBeInTheDocument();
        expect(screen.getByRole('button', { name: /Retry/i })).toBeInTheDocument();
    });

    test('city dropdown keeps only cities of the selected marz', async () => {
        ApiService.getCities.mockResolvedValue(['Yerevan', 'Sevan', 'Gyumri', 'Tsaghkadzor']);
        ApiService.getGeoCatalog.mockResolvedValue([
            { name: 'Yerevan', marz: 'Yerevan' },
            { name: 'Sevan', marz: 'Gegharkunik' },
            { name: 'Gyumri', marz: 'Shirak' },
            { name: 'Tsaghkadzor', marz: 'Kotayk' }
        ]);
        renderRooms();
        await waitFor(() => {
            const labels = [...screen.getByLabelText('City').options].map((option) => option.textContent);
            expect(labels).toEqual(expect.arrayContaining(['All cities', 'Yerevan', 'Gyumri', 'Sevan']));
        });

        userEvent.selectOptions(screen.getByLabelText('Region'), 'Gegharkunik');

        await waitFor(() => {
            const labels = [...screen.getByLabelText('City').options].map((option) => option.textContent);
            expect(labels).toEqual(['All cities', 'Sevan']);
        });
    });

    test('the "Checked by guests" order is sent to the server and explained', async () => {
        renderRooms();
        const sort = await screen.findByLabelText('Sort by');
        expect(screen.queryByText(/A discount cannot buy/)).not.toBeInTheDocument();
        userEvent.selectOptions(sort, 'checked');
        await waitFor(() => expect(lastSearchQuery().sortBy).toBe('GUEST_CHECKED'));
        expect(screen.getByText(/A discount cannot buy a higher place/)).toBeInTheDocument();
        userEvent.selectOptions(sort, 'price');
        await waitFor(() => expect(lastSearchQuery()).toMatchObject({ sortBy: 'ROOM_PRICE', sortDirection: 'ASC' }));
    });

    test('the sort order comes from the URL', async () => {
        renderRooms('/rooms?sort=checked');
        expect(await screen.findByLabelText('Sort by')).toHaveValue('checked');
        await waitFor(() => expect(lastSearchQuery().sortBy).toBe('GUEST_CHECKED'));
    });

    test('an unknown sort value in the URL is ignored', async () => {
        renderRooms('/rooms?sort=paid');
        expect(await screen.findByLabelText('Sort by')).toHaveValue('');
        await waitFor(() => expect(ApiService.searchRooms).toHaveBeenCalled());
        expect(lastSearchQuery().sortBy).toBeUndefined();
    });

    test('Lake stay filter sends stayTag LAKE', async () => {
        renderRooms();
        await screen.findByLabelText(/Stay/i);
        userEvent.selectOptions(screen.getByLabelText(/Stay/i), 'LAKE');
        await waitFor(() => expect(lastSearchQuery().stayTag).toBe('LAKE'));
    });
});
