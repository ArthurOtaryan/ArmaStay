/** Where the map opens. Bounds are [[south, west], [north, east]]. */
export const MAP_REGIONS = {
    armenia: { center: [40.07, 44.95], zoom: 7, bounds: [[38.7, 43.3], [41.5, 46.8]] }
};

/** How far the map can be dragged: from Armenia to the Egyptian resorts, and not much past either. */
export const MAP_BOUNDS = [[25, 25], [44, 51]];

export const inRegion = ({ bounds: [[south, west], [north, east]] }, [lat, lng]) => (
    lat >= south && lat <= north && lng >= west && lng <= east
);
