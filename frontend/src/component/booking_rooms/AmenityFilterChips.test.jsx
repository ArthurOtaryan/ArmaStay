import { useState } from 'react';
import { fireEvent, render, screen, within } from '@testing-library/react';
import AmenityFilterChips, { parseAmenityFilter } from './AmenityFilterChips';
import { UiLocaleProvider } from '../../context/UiLocaleContext';
import { AMENITY_CATALOG } from '../../service/amenityCatalog.fixture';
import { buildRoomSearchQuery } from '../../service/roomSearchQuery';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: { getAmenityCatalog: jest.fn() }
}));

let latest = '';
const Harness = ({ initial = '' }) => {
    const [value, setValue] = useState(initial);
    latest = value;
    return (
        <UiLocaleProvider>
            <AmenityFilterChips value={value} onChange={setValue} catalog={AMENITY_CATALOG} />
        </UiLocaleProvider>
    );
};

describe('amenity search filters (AMN-4)', () => {
    beforeEach(() => {
        window.localStorage.clear();
        latest = '';
    });

    test('popular chips first, the rest behind "More amenities"; several chips combine', () => {
        render(<Harness />);
        const group = screen.getByRole('group', { name: 'Amenities' });
        const names = () => within(group).getAllByRole('button').map((button) => button.textContent.trim());
        expect(names()).toEqual(['Wi-Fi', 'Air conditioning', 'Parking', 'Heating', 'Balcony', 'BBQ grill (mangal)', 'More amenities']);

        fireEvent.click(within(group).getByRole('button', { name: /Air conditioning/ }));
        fireEvent.click(within(group).getByRole('button', { name: /Parking/ }));
        expect(latest).toBe('AIR_CONDITIONING,PARKING');

        fireEvent.click(within(group).getByRole('button', { name: 'More amenities' }));
        fireEvent.click(within(group).getByRole('button', { name: /Tonir/ }));
        expect(latest).toBe('AIR_CONDITIONING,PARKING,TONIR');
        fireEvent.click(within(group).getByRole('button', { name: 'Fewer' }));
        expect(within(group).getByRole('button', { name: /Tonir/ })).toHaveAttribute('aria-pressed', 'true');

        fireEvent.click(within(group).getByRole('button', { name: /Parking/ }));
        expect(latest).toBe('AIR_CONDITIONING,TONIR');
    });

    test('the filter reaches the search request as one comma list', () => {
        expect(parseAmenityFilter(' WIFI, ,PARKING ')).toEqual(['WIFI', 'PARKING']);
        expect(buildRoomSearchQuery({ city: 'Yerevan', amenities: 'WIFI,PARKING' }).amenities).toBe('WIFI,PARKING');
        expect(buildRoomSearchQuery({ city: 'Yerevan', amenities: ['AIR_CONDITIONING'] }).amenities).toBe('AIR_CONDITIONING');
        expect(buildRoomSearchQuery({ city: 'Yerevan', amenities: '' }).amenities).toBeUndefined();
    });
});
