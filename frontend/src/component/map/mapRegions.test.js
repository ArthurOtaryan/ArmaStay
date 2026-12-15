import { MAP_BOUNDS, MAP_REGIONS, inRegion } from './mapRegions';

const YEREVAN = [40.1792, 44.4991];
const RESORTS = [[27.2579, 33.8116], [27.9158, 34.33]]; // Hurghada, Sharm El Sheikh

test('the map opens on Armenia only', () => {
    expect(inRegion(MAP_REGIONS.armenia, YEREVAN)).toBe(true);
    RESORTS.forEach((resort) => expect(inRegion(MAP_REGIONS.armenia, resort)).toBe(false));
});

test('the map can be dragged to the Egyptian resorts', () => {
    [YEREVAN, ...RESORTS].forEach((point) => expect(inRegion({ bounds: MAP_BOUNDS }, point)).toBe(true));
});
