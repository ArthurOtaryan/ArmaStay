import { t } from './uiLocale';

/** Canonical English DB names → display labels. Values sent to the API stay English. */
export const CITY_LABELS = {
    Yerevan: { en: 'Yerevan', ru: 'Ереван', hy: 'Երևան' },
    Sevan: { en: 'Sevan', ru: 'Севан', hy: 'Սևան' },
    Dilijan: { en: 'Dilijan', ru: 'Дилижан', hy: 'Դիլիջան' },
    'Sharm El Sheikh': { en: 'Sharm El Sheikh', ru: 'Шарм-эль-Шейх', hy: 'Շարմ էլ Շեյխ' },
    Hurghada: { en: 'Hurghada', ru: 'Хургада', hy: 'Հուրգադա' },
    Gyumri: { en: 'Gyumri', ru: 'Гюмри', hy: 'Գյումրի' },
    Vanadzor: { en: 'Vanadzor', ru: 'Ванадзор', hy: 'Վանաձոր' },
    Kapan: { en: 'Kapan', ru: 'Капан', hy: 'Կապան' },
    Jermuk: { en: 'Jermuk', ru: 'Джермук', hy: 'Ջերմուկ' },
    Tsaghkadzor: { en: 'Tsaghkadzor', ru: 'Цахкадзор', hy: 'Ծաղկաձոր' },
    Goris: { en: 'Goris', ru: 'Горис', hy: 'Գորիս' },
    Ashtarak: { en: 'Ashtarak', ru: 'Аштарак', hy: 'Աշտարակ' },
    Hrazdan: { en: 'Hrazdan', ru: 'Раздан', hy: 'Հրազդան' },
    Ijevan: { en: 'Ijevan', ru: 'Иджеван', hy: 'Իջևան' },
    Armavir: { en: 'Armavir', ru: 'Армавир', hy: 'Արմավիր' },
    Abovyan: { en: 'Abovyan', ru: 'Абовян', hy: 'Աբովյան' },
    Gavar: { en: 'Gavar', ru: 'Гавар', hy: 'Գավառ' },
    Garni: { en: 'Garni', ru: 'Гарни', hy: 'Գառնի' },
    Stepanavan: { en: 'Stepanavan', ru: 'Степанаван', hy: 'Ստեփանավան' },
    Sisian: { en: 'Sisian', ru: 'Сисиан', hy: 'Սիսիան' },
    Alaverdi: { en: 'Alaverdi', ru: 'Алаверди', hy: 'Ալավերդի' }
};

/** Resorts outside Armenia: routes by car cannot include them. */
export const TOWNS_ABROAD = ['Sharm El Sheikh', 'Hurghada'];

export const MARZ_LABELS = {
    Egypt: { en: 'Egypt', ru: 'Египет', hy: 'Եգիպտոս' },
    Aragatsotn: { en: 'Aragatsotn', ru: 'Арагацотн', hy: 'Արագածոտն' },
    Armavir: { en: 'Armavir', ru: 'Армавир', hy: 'Արմավիր' },
    Gegharkunik: { en: 'Gegharkunik', ru: 'Гегаркуник', hy: 'Գեղարքունիք' },
    Kotayk: { en: 'Kotayk', ru: 'Котайк', hy: 'Կոտայք' },
    Lori: { en: 'Lori', ru: 'Лори', hy: 'Լոռի' },
    Shirak: { en: 'Shirak', ru: 'Ширак', hy: 'Շիրակ' },
    Syunik: { en: 'Syunik', ru: 'Сюник', hy: 'Սյունիք' },
    Tavush: { en: 'Tavush', ru: 'Тавуш', hy: 'Տավուշ' },
    'Vayots Dzor': { en: 'Vayots Dzor', ru: 'Вайоц Дзор', hy: 'Վայոց ձոր' },
    Yerevan: { en: 'Yerevan', ru: 'Ереван', hy: 'Երևան' }
};

export const STAY_TAG_LABELS = {
    LAKE: { en: 'Lake', ru: 'Озеро', hy: 'Լիճ' },
    SKI: { en: 'Ski', ru: 'Горные лыжи', hy: 'Դահուկային' },
    SPA: { en: 'Spa', ru: 'Спа', hy: 'Սպա' },
    WINE: { en: 'Wine', ru: 'Вино', hy: 'Գինի' },
    MONASTERY: { en: 'Monastery', ru: 'Монастырь', hy: 'Վանք' },
    CITY: { en: 'City', ru: 'Город', hy: 'Քաղաք' }
};

const COLLATOR = {
    en: new Intl.Collator('en'),
    ru: new Intl.Collator('ru'),
    hy: new Intl.Collator('hy')
};

function lookup(map, name) {
    if (!name) {
        return null;
    }
    if (map[name]) {
        return map[name];
    }
    const needle = String(name).trim().toLowerCase();
    const key = Object.keys(map).find((item) => item.toLowerCase() === needle);
    return key ? map[key] : null;
}

export function labelCity(name, locale = 'en') {
    const entry = lookup(CITY_LABELS, name);
    return entry ? t(entry, locale) : (name || '');
}

export function labelMarz(name, locale = 'en') {
    const entry = lookup(MARZ_LABELS, name);
    return entry ? t(entry, locale) : (name || '');
}

export function labelStayTag(tag, locale = 'en') {
    const entry = lookup(STAY_TAG_LABELS, String(tag || '').toUpperCase());
    return entry ? t(entry, locale) : '';
}

export function labeledCities(cities, locale = 'en') {
    const collator = COLLATOR[locale] || COLLATOR.en;
    return (cities || [])
        .map((value) => ({ value, label: labelCity(value, locale) }))
        .sort((left, right) => collator.compare(left.label, right.label));
}

export function labeledMarzes(marzes, locale = 'en') {
    const collator = COLLATOR[locale] || COLLATOR.en;
    return (marzes || [])
        .map((value) => ({ value, label: labelMarz(value, locale) }))
        .sort((left, right) => collator.compare(left.label, right.label));
}
