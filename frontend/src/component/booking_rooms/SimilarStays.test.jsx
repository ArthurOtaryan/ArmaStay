import { render, screen, waitFor } from '@testing-library/react';
import SimilarStays from './SimilarStays';
import ApiService from '../../service/ApiService';
import { UiLocaleProvider } from '../../context/UiLocaleContext';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: { searchRooms: jest.fn() }
}));
jest.mock('../common/RoomResult', () => ({ roomSearchResults }) => (
    <ul>{roomSearchResults.map((room) => <li key={room.id}>{room.title}</li>)}</ul>
));

const renderSimilar = (city) => render(<UiLocaleProvider><SimilarStays roomId={5} city={city} /></UiLocaleProvider>);

test('best rated stays of the same town, without the one on screen', async () => {
    ApiService.searchRooms.mockResolvedValue({ roomList: [
        { id: 5, title: 'This one' }, { id: 6, title: 'A' }, { id: 7, title: 'B' }, { id: 8, title: 'C' }
    ] });
    renderSimilar('Dilijan');
    expect(await screen.findByText('A')).toBeInTheDocument();
    expect(screen.getAllByRole('listitem')).toHaveLength(3);
    expect(screen.queryByText('This one')).not.toBeInTheDocument();
    expect(ApiService.searchRooms).toHaveBeenCalledWith({ city: 'Dilijan', sortBy: 'AVG_RATING', sortDirection: 'DESC', limit: 4 });
});

test('shows nothing without a town or without other stays', async () => {
    ApiService.searchRooms.mockResolvedValue({ roomList: [{ id: 5, title: 'This one' }] });
    const { container, rerender } = renderSimilar(null);
    expect(ApiService.searchRooms).not.toHaveBeenCalled();
    rerender(<UiLocaleProvider><SimilarStays roomId={5} city="Goris" /></UiLocaleProvider>);
    await waitFor(() => expect(ApiService.searchRooms).toHaveBeenCalled());
    expect(container).toBeEmptyDOMElement();
});
