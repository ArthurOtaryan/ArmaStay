import ApiService from './ApiService';

/**
 * The amenity catalog from GET /rooms/amenities (AMN). Loaded once per page load and shared by the host form,
 * the room page, the search filters and the admin card. All three languages come with it; pick one with label().
 */
let cached = null;

export function loadAmenityCatalog() {
    if (!cached) {
        // Promise.resolve().then: a missing or throwing client becomes a rejection, and callers just show nothing.
        cached = Promise.resolve()
            .then(() => ApiService.getAmenityCatalog())
            .then((catalog) => normalizeCatalog(catalog))
            .catch((error) => {
                cached = null;
                throw error;
            });
    }
    return cached;
}

/** Tests reset the cache between cases. */
export function resetAmenityCatalogCache() {
    cached = null;
}

export function normalizeCatalog(catalog) {
    const amenities = Array.isArray(catalog?.amenities) ? catalog.amenities : [];
    const categories = Array.isArray(catalog?.categories) ? catalog.categories : [];
    const byCode = {};
    amenities.forEach((amenity) => {
        byCode[amenity.code] = amenity;
    });
    return { amenities, categories, byCode };
}

export function label(labels, locale) {
    if (!labels) {
        return '';
    }
    return labels[locale] || labels.en || '';
}

export function amenityLabel(catalog, code, locale) {
    const amenity = catalog?.byCode?.[code];
    return amenity ? label(amenity.labels, locale) : code;
}

/** "100 Mbit/s", "free", "in every room"; '' when there is no detail. */
export function detailText(amenity, detail, locale) {
    if (!amenity?.detail || detail === undefined || detail === null || detail === '') {
        return '';
    }
    if (amenity.detail.type === 'number') {
        return `${detail} ${label(amenity.detail.unit, locale)}`;
    }
    const option = (amenity.detail.options || []).find((item) => item.code === detail);
    return option ? label(option.labels, locale) : '';
}

export function byPopularity(amenities) {
    return [...(amenities || [])].sort((a, b) => (a.popular ?? 999) - (b.popular ?? 999));
}

/** The host's ticks as the request expects them: "WIFI:100,PARKING:FREE,KITCHEN" (catalog order). */
export function serializeSelection(selection, catalog) {
    const codes = catalog?.amenities?.map((amenity) => amenity.code) || Object.keys(selection || {});
    return codes
        .filter((code) => selection && Object.prototype.hasOwnProperty.call(selection, code))
        .map((code) => {
            const detail = selection[code];
            return detail === undefined || detail === null || detail === '' ? code : `${code}:${detail}`;
        })
        .join(',');
}

/** room.amenities ([{code, detail}]) → {code: detail}. */
export function selectionFromRoom(room) {
    const selection = {};
    (room?.amenities || []).forEach((item) => {
        if (item?.code) {
            selection[item.code] = item.detail ?? '';
        }
    });
    return selection;
}

/** Case- and accent-insensitive match on the label in every language and the code. */
export function matchesQuery(amenity, query) {
    const needle = String(query || '').trim().toLowerCase();
    if (!needle) {
        return true;
    }
    const haystack = [amenity.code, ...Object.values(amenity.labels || {})].join(' ').toLowerCase();
    return haystack.includes(needle);
}

/**
 * The room page block: the first `limit` ticked amenities by popularity, all ticked ones by category, and
 * "No X" lines only for key amenities (Wi-Fi, air conditioning, heating, parking) that are not ticked.
 */
export function roomAmenitySummary(catalog, roomAmenities, limit = 6) {
    const ticked = {};
    (roomAmenities || []).forEach((item) => {
        if (catalog?.byCode?.[item.code]) {
            ticked[item.code] = item.detail ?? '';
        }
    });
    const tickedList = byPopularity(catalog?.amenities || []).filter((amenity) => amenity.code in ticked);
    const groups = (catalog?.categories || [])
        .map((category) => ({
            category,
            items: (catalog.amenities || []).filter((amenity) => amenity.category === category.code && amenity.code in ticked)
        }))
        .filter((group) => group.items.length > 0);
    const missingKey = (catalog?.amenities || []).filter((amenity) => amenity.key && !(amenity.code in ticked));
    return { ticked, top: tickedList.slice(0, limit), total: tickedList.length, groups, missingKey };
}
