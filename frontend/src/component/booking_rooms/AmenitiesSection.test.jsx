import { fireEvent, render, screen } from '@testing-library/react';
import AmenitiesSection from './AmenitiesSection';
import { UiLocaleProvider } from '../../context/UiLocaleContext';
import { AMENITY_CATALOG } from '../../service/amenityCatalog.fixture';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: { getAmenityCatalog: jest.fn() }
}));

const renderBlock = (amenities, locale = 'en') => {
    window.localStorage.setItem('hb-ui-locale', locale);
    return render(
        <UiLocaleProvider>
            <AmenitiesSection amenities={amenities} catalog={AMENITY_CATALOG} />
        </UiLocaleProvider>
    );
};

const SEVEN = [
    { code: 'TONIR' }, { code: 'BALCONY' }, { code: 'WIFI', detail: '100' }, { code: 'PARKING', detail: 'FREE' },
    { code: 'MOUNTAIN_VIEW' }, { code: 'BBQ_GRILL' }, { code: 'BACKUP_POWER' }
];

describe('room page amenities block (AMN-3)', () => {
    beforeEach(() => window.localStorage.clear());

    test('top six by popularity with details, then "Show all 7" by category', () => {
        renderBlock(SEVEN);
        expect(screen.getByText('Wi-Fi')).toBeInTheDocument();
        expect(screen.getByText('· 100 Mbit/s')).toBeInTheDocument();
        expect(screen.getByText('· free')).toBeInTheDocument();
        expect(screen.queryByText('Tonir (clay oven)')).not.toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', { name: 'Show all 7' }));
        expect(screen.getByText('Tonir (clay oven)')).toBeInTheDocument();
        expect(screen.getByText('Armenian specifics')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Show less' })).toBeInTheDocument();
    });

    test('absence only for key amenities that are not ticked', () => {
        renderBlock([{ code: 'WIFI' }, { code: 'BALCONY' }]);
        expect(screen.getByText('No air conditioning')).toBeInTheDocument();
        expect(screen.getByText('No heating')).toBeInTheDocument();
        expect(screen.getByText('No parking')).toBeInTheDocument();
        expect(screen.queryByText('No Wi-Fi')).not.toBeInTheDocument();
        expect(screen.queryByText(/No balcony/i)).not.toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /Show all/ })).not.toBeInTheDocument();
    });

    test('Russian labels; no ticks = no "No X" accusations, just a neutral line', () => {
        const { unmount } = renderBlock([{ code: 'PARKING', detail: 'PAID' }], 'ru');
        expect(screen.getByText('Удобства')).toBeInTheDocument();
        expect(screen.getByText('· платная')).toBeInTheDocument();
        expect(screen.getByText('Нет кондиционера')).toBeInTheDocument();
        unmount();

        renderBlock([], 'en');
        expect(screen.getByText('The host has not listed amenities yet.')).toBeInTheDocument();
        expect(screen.queryByText('No air conditioning')).not.toBeInTheDocument();
    });

    test('nothing is rendered when the room carries no amenity data', () => {
        const { container } = renderBlock(undefined);
        expect(container.querySelector('.amenities-block')).toBeNull();
    });
});
