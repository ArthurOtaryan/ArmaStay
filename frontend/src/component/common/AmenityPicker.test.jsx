import { useState } from 'react';
import { fireEvent, render, screen, within } from '@testing-library/react';
import AmenityPicker from './AmenityPicker';
import { UiLocaleProvider } from '../../context/UiLocaleContext';
import { AMENITY_CATALOG } from '../../service/amenityCatalog.fixture';
import { serializeSelection } from '../../service/amenityCatalog';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: { getAmenityCatalog: jest.fn() }
}));

let latest = {};
const Harness = ({ initial = {} }) => {
    const [value, setValue] = useState(initial);
    latest = value;
    return (
        <UiLocaleProvider>
            <AmenityPicker value={value} onChange={setValue} catalog={AMENITY_CATALOG} />
        </UiLocaleProvider>
    );
};

describe('host amenity picker (AMN-2)', () => {
    beforeEach(() => {
        window.localStorage.clear();
        latest = {};
    });

    test('popular chips on top tick amenities; the category list ticks too', () => {
        render(<Harness />);
        const popular = screen.getByLabelText('Popular');
        expect(within(popular).getAllByRole('button').map((button) => button.textContent.trim())).toEqual(
            ['Wi-Fi', 'Air conditioning', 'Parking', 'Heating', 'Balcony', 'BBQ grill (mangal)', 'Mountain view', 'Generator / backup power']);

        fireEvent.click(within(popular).getByRole('button', { name: /Parking/ }));
        expect(latest).toEqual({ PARKING: '' });
        expect(within(popular).getByRole('button', { name: /Parking/ })).toHaveAttribute('aria-pressed', 'true');

        fireEvent.click(screen.getByRole('checkbox', { name: /Tonir/ }));
        expect(Object.keys(latest)).toEqual(['PARKING', 'TONIR']);
        expect(screen.getByText('2 selected')).toBeInTheDocument();
    });

    test('short details: parking free/paid, air conditioning where, Wi-Fi speed', () => {
        render(<Harness initial={{ PARKING: '', AIR_CONDITIONING: '', WIFI: '' }} />);
        fireEvent.change(screen.getByLabelText('Parking: Price'), { target: { value: 'FREE' } });
        fireEvent.change(screen.getByLabelText('Air conditioning: Where'), { target: { value: 'ONE_ROOM' } });
        fireEvent.change(screen.getByLabelText('Wi-Fi: Speed, Mbit/s (optional)'), { target: { value: '80' } });
        expect(serializeSelection(latest, AMENITY_CATALOG)).toBe('WIFI:80,AIR_CONDITIONING:ONE_ROOM,PARKING:FREE');
        expect(screen.queryByLabelText(/Balcony:/)).not.toBeInTheDocument();
    });

    test('search filters the list in any language and unticking removes the amenity', () => {
        render(<Harness initial={{ WIFI: '50' }} />);
        fireEvent.change(screen.getByLabelText('Search amenities'), { target: { value: 'мангал' } });
        expect(screen.getByRole('checkbox', { name: /BBQ grill/ })).toBeInTheDocument();
        expect(screen.queryByRole('checkbox', { name: /Wi-Fi/ })).not.toBeInTheDocument();
        expect(screen.queryByLabelText('Popular')).not.toBeInTheDocument();

        fireEvent.change(screen.getByLabelText('Search amenities'), { target: { value: 'zzz' } });
        expect(screen.getByText('Nothing found')).toBeInTheDocument();

        fireEvent.change(screen.getByLabelText('Search amenities'), { target: { value: '' } });
        fireEvent.click(screen.getByRole('checkbox', { name: /Wi-Fi/ }));
        expect(latest).toEqual({});
    });
});
