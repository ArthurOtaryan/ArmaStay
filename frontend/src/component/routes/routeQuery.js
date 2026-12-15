/**
 * The route planner form <-> a link (/route?start=2027-05-10&adults=3&legs=Yerevan:2,Dilijan:2,Sevan:1&budget=500&kind=HOUSE).
 * The chat answers with such a link (RouteChatResponder.link on the server) and the login page brings the guest back to it.
 */
const ISO_DAY = /^\d{4}-\d{2}-\d{2}$/;
const KINDS = ['HOTEL', 'HOUSE'];
const MAX_LEGS = 6;

const clampInt = (value, min, max) => {
    const n = Number.parseInt(value, 10);
    if (!Number.isFinite(n)) {
        return null;
    }
    return Math.min(max, Math.max(min, n));
};

export function formToQuery(form) {
    const params = new URLSearchParams();
    if (form.startDate) {
        params.set('start', form.startDate);
    }
    params.set('adults', String(Number(form.adults) || 1));
    if (Number(form.children) > 0) {
        params.set('children', String(Number(form.children)));
    }
    params.set('legs', form.legs
        .filter((leg) => leg.place)
        .map((leg) => `${leg.place.replace(/ /g, '_')}:${Number(leg.nights) || 1}`)
        .join(','));
    if (form.budget) {
        params.set('budget', String(form.budget));
    }
    if (form.kind) {
        params.set('kind', form.kind);
    }
    if (form.from) {
        params.set('from', form.from.replace(/ /g, '_'));
    }
    if (form.to) {
        params.set('to', form.to.replace(/ /g, '_'));
    }
    return `?${params.toString().replace(/%3A/g, ':').replace(/%2C/g, ',')}`;
}

/** Form filled from the link, or null when the link carries no route (fewer than two stops). */
export function queryToForm(search, base) {
    const params = new URLSearchParams(search || '');
    const legs = (params.get('legs') || '')
        .split(',')
        .map((part) => part.trim())
        .filter(Boolean)
        .slice(0, MAX_LEGS)
        .map((part, index) => {
            const [rawPlace, rawNights] = part.split(':');
            return {
                id: index + 1,
                place: (rawPlace || '').replace(/_/g, ' ').trim(),
                nights: clampInt(rawNights, 1, 7) || 1,
            };
        })
        .filter((leg) => leg.place);
    if (legs.length < 2) {
        return null;
    }
    const start = params.get('start');
    const kind = (params.get('kind') || '').toUpperCase();
    const budget = clampInt(params.get('budget'), 1, 1000000);
    return {
        ...base,
        startDate: start && ISO_DAY.test(start) ? start : base.startDate,
        adults: clampInt(params.get('adults'), 1, 16) || base.adults,
        children: clampInt(params.get('children'), 0, 10) || 0,
        budget: budget ? String(budget) : '',
        kind: KINDS.includes(kind) ? kind : '',
        from: town(params.get('from')),
        to: town(params.get('to')),
        legs,
    };
}

/**
 * Town centres for the start and finish of a suggested trip (same numbers as CityGeoCatalog on the server).
 * A trip suggested by the chat ends where it began, so the map draws it as a loop.
 */
export const TOWN_CENTERS = {
    Yerevan: [40.1792, 44.4991], Sevan: [40.555, 44.9531], Gavar: [40.358, 45.126], Dilijan: [40.7408, 44.8631],
    Gyumri: [40.7942, 43.8453], Vanadzor: [40.8128, 44.4883], Kapan: [39.2075, 46.4058], Jermuk: [39.8417, 45.6722],
    Tsaghkadzor: [40.5333, 44.7167], Goris: [39.5078, 46.3386], Ashtarak: [40.2991, 44.362], Ijevan: [40.8756, 45.1492],
};

function town(raw) {
    const name = (raw || '').replace(/_/g, ' ').trim();
    return TOWN_CENTERS[name] ? name : '';
}

/** [[lat, lng], …] of the whole trip: start, every stop, finish (endpoints only when known). */
export function loopPoints(legs, from, to) {
    const stops = legs.map((leg) => [leg.latitude, leg.longitude]);
    const start = from && TOWN_CENTERS[from];
    const finish = to && TOWN_CENTERS[to];
    return [...(start ? [start] : []), ...stops, ...(finish ? [finish] : [])];
}

const RU_IN = {
    Yerevan: 'в Ереване', Dilijan: 'в Дилижане', Sevan: 'в Севане', Gyumri: 'в Гюмри', Goris: 'в Горисе',
    Jermuk: 'в Джермуке', Tsaghkadzor: 'в Цахкадзоре', Ijevan: 'в Иджеване', Vanadzor: 'в Ванадзоре',
    Kapan: 'в Капане', Yeghegnadzor: 'в Ехегнадзоре', Ashtarak: 'в Аштараке', Garni: 'в Гарни',
};

/** "in Dilijan" / "в Дилижане" / "Դիլիջանում" — label is the town name already in the guest's language. */
export function inTown(place, label, locale) {
    if (locale === 'ru') {
        return RU_IN[place] || `в ${label}`;
    }
    if (locale === 'hy') {
        return `${label}ում`;
    }
    return `in ${label}`;
}

/** Form filled from a parsed draft (POST /routes/parse): only what was understood replaces the form. */
export function draftToForm(draft, base) {
    if (!draft) {
        return base;
    }
    const legs = (draft.legs || []).slice(0, MAX_LEGS).map((leg, index) => ({
        id: Date.now() + index,
        place: leg.place || '',
        nights: clampInt(leg.nights, 1, 7) || 1,
    }));
    const kind = (draft.preferences?.propertyKind || '').toUpperCase();
    return {
        ...base,
        startDate: draft.startDate || base.startDate,
        adults: draft.adults || base.adults,
        children: draft.children ?? base.children,
        budget: draft.budgetTotalMax ? String(Math.round(Number(draft.budgetTotalMax))) : base.budget,
        kind: KINDS.includes(kind) ? kind : base.kind,
        legs: legs.length >= 2 ? legs : base.legs,
    };
}
