import { t } from './uiLocale';
import { labelCity, labelMarz, labelStayTag, STAY_TAG_LABELS } from './geoLabels';

export const STAY_TAGS = Object.keys(STAY_TAG_LABELS);

export const STAY_TAG_OPTIONS = [
    { value: '', en: 'Any stay', ru: 'Любой отдых', hy: 'Ցանկացած հանգիստ' },
    { value: 'LAKE', ...STAY_TAG_LABELS.LAKE },
    { value: 'SKI', ...STAY_TAG_LABELS.SKI },
    { value: 'SPA', ...STAY_TAG_LABELS.SPA },
    { value: 'WINE', ...STAY_TAG_LABELS.WINE },
    { value: 'MONASTERY', ...STAY_TAG_LABELS.MONASTERY },
    { value: 'CITY', ...STAY_TAG_LABELS.CITY }
];

export const MARZ_OPTIONS = [
    'Aragatsotn',
    'Armavir',
    'Gegharkunik',
    'Kotayk',
    'Lori',
    'Shirak',
    'Syunik',
    'Tavush',
    'Vayots Dzor',
    'Yerevan'
];

export function stayTagCaption(tag, locale = 'en') {
    return labelStayTag(tag, locale);
}

export function stayGeoLine(room, locale = 'en') {
    const city = labelCity(room?.city, locale);
    const marz = labelMarz(room?.marz, locale);
    const tags = Array.isArray(room?.stayTags)
        ? room.stayTags.map((tag) => stayTagCaption(tag, locale)).filter(Boolean)
        : [];
    const parts = [];
    if (city) {
        parts.push(city);
    }
    if (marz && marz !== city) {
        parts.push(marz);
    }
    parts.push(...tags);
    return parts.filter(Boolean).join(' · ');
}

export function stayTagOptionLabel(option, locale = 'en') {
    return t(option, locale);
}

function sameGeoName(left, right) {
    return String(left || '').trim().toLowerCase() === String(right || '').trim().toLowerCase();
}

/** Cities that belong to the selected marz. An empty catalog leaves the full list so the dropdown does not go blank while it loads. */
export function citiesInMarz(cities, catalog, marz) {
    const list = Array.isArray(cities) ? cities : [];
    if (!marz) {
        return list;
    }
    const rows = Array.isArray(catalog) ? catalog : [];
    if (rows.length === 0) {
        return list;
    }
    const allowed = new Set(
        rows
            .filter((row) => sameGeoName(row?.marz, marz))
            .map((row) => String(row?.name || '').trim().toLowerCase())
            .filter(Boolean)
    );
    return list.filter((city) => allowed.has(String(city).trim().toLowerCase()));
}
