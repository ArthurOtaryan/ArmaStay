import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import HomePage from './component/home/HomePage';
import ApiService from './service/ApiService';

jest.mock('./service/ApiService', () => ({
    __esModule: true,
    default: {
        searchRooms: jest.fn(),
        getCities: jest.fn(),
        isAuthenticated: jest.fn(() => false),
        isAdmin: jest.fn(() => false),
        isLandlord: jest.fn(() => false)
    }
}));

test('home is ArmaStay, not the CRA learn react template', async () => {
    ApiService.searchRooms.mockResolvedValue({ statusCode: 200, roomList: [] });
    ApiService.getCities.mockResolvedValue(['Yerevan']);

    render(
        <MemoryRouter>
            <HomePage />
        </MemoryRouter>
    );

    expect(await screen.findByRole('heading', { level: 1, name: /ArmaStay/i })).toBeInTheDocument();
    expect(screen.getByText(/hotel room or a house in Armenia/i)).toBeInTheDocument();
    expect(screen.queryByText(/learn react/i)).not.toBeInTheDocument();
});
