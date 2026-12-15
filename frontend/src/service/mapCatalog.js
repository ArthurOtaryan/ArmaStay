import { isHouseListing, PROPERTY_KIND } from '../constants/propertyKind';
import { buildRoomSearchQuery, CATALOG_SEARCH_LIMIT } from './roomSearchQuery';

export function mapPinKind(room) {
    return isHouseListing(room) ? 'house' : 'hotel';
}

export function mapSearchQuery(propertyKind) {
    return buildRoomSearchQuery({
        propertyKind,
        limit: CATALOG_SEARCH_LIMIT
    });
}

export function catalogHref(propertyKind) {
    const kind = String(propertyKind || '').toUpperCase();
    if (kind === PROPERTY_KIND.HOTEL || kind === PROPERTY_KIND.HOUSE) {
        return `/rooms?propertyKind=${kind}`;
    }
    return '/rooms';
}
