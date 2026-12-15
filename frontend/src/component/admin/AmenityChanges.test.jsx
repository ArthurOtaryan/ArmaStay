import { render, screen } from '@testing-library/react';
import AmenityChanges from './AmenityChanges';
import ApiService from '../../service/ApiService';
import { UiLocaleProvider } from '../../context/UiLocaleContext';
import { RAW_AMENITY_CATALOG } from '../../service/amenityCatalog.fixture';
import { resetAmenityCatalogCache } from '../../service/amenityCatalog';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: { getAmenityCatalog: jest.fn() }
}));

describe('admin sees what changed in the amenities (AMN-2)', () => {
    beforeEach(() => {
        window.localStorage.clear();
        resetAmenityCatalogCache();
        ApiService.getAmenityCatalog.mockResolvedValue(RAW_AMENITY_CATALOG);
    });

    test('added, removed and changed details are listed with labels', async () => {
        render(
            <UiLocaleProvider>
                <AmenityChanges
                    changes={{
                        hasChanges: true,
                        added: [{ code: 'AIR_CONDITIONING', detail: 'ALL_ROOMS' }],
                        removed: [{ code: 'TONIR' }],
                        changed: [{ code: 'PARKING', fromDetail: 'FREE', detail: 'PAID' }]
                    }}
                    amenities={[{ code: 'AIR_CONDITIONING', detail: 'ALL_ROOMS' }, { code: 'PARKING', detail: 'PAID' }]}
                />
            </UiLocaleProvider>
        );
        expect(await screen.findByText('Air conditioning (in every room)')).toBeInTheDocument();
        expect(screen.getByText('Tonir (clay oven)')).toBeInTheDocument();
        expect(screen.getByText('Parking: free → paid')).toBeInTheDocument();
    });

    test('no changes says so; no data shows nothing', async () => {
        const { rerender } = render(
            <UiLocaleProvider>
                <AmenityChanges changes={{ hasChanges: false, added: [], removed: [], changed: [] }} />
            </UiLocaleProvider>
        );
        expect(await screen.findByText('No amenity changes.')).toBeInTheDocument();
        rerender(<UiLocaleProvider><AmenityChanges changes={null} /></UiLocaleProvider>);
        expect(screen.queryByText('No amenity changes.')).not.toBeInTheDocument();
    });
});
