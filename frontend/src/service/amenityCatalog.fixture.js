import { normalizeCatalog } from './amenityCatalog';

/** A small slice of GET /rooms/amenities for frontend tests (same shape as the real catalog). */
export const RAW_AMENITY_CATALOG = {
    categories: [
        { code: 'BASICS', icon: 'fa-star', labels: { en: 'Basics', ru: 'Основное', hy: 'Հիմնական' } },
        { code: 'OUTDOOR', icon: 'fa-tree', labels: { en: 'Outside and views', ru: 'Снаружи и вид', hy: 'Դրսում և տեսարան' } },
        { code: 'LOCAL', icon: 'fa-mountain-sun', labels: { en: 'Armenian specifics', ru: 'Для Армении', hy: 'Հայաստանին հատուկ' } }
    ],
    amenities: [
        {
            code: 'WIFI', category: 'BASICS', icon: 'fa-wifi', popular: 1, key: true, aspect: 'WIFI',
            labels: { en: 'Wi-Fi', ru: 'Wi-Fi', hy: 'Wi-Fi' },
            absent: { en: 'No Wi-Fi', ru: 'Нет Wi-Fi', hy: 'Wi-Fi չկա' },
            detail: { type: 'number', min: 1, max: 1000, label: { en: 'Speed, Mbit/s (optional)', ru: 'Скорость, Мбит/с (необязательно)', hy: 'Արագություն' }, unit: { en: 'Mbit/s', ru: 'Мбит/с', hy: 'Մբիթ/վ' } }
        },
        {
            code: 'AIR_CONDITIONING', category: 'BASICS', icon: 'fa-snowflake', popular: 2, key: true, aspect: 'HEATING_COOLING',
            labels: { en: 'Air conditioning', ru: 'Кондиционер', hy: 'Օդորակիչ' },
            absent: { en: 'No air conditioning', ru: 'Нет кондиционера', hy: 'Օդորակիչ չկա' },
            detail: {
                type: 'choice', label: { en: 'Where', ru: 'Где', hy: 'Որտեղ' },
                options: [
                    { code: 'ALL_ROOMS', labels: { en: 'in every room', ru: 'во всех комнатах', hy: 'բոլոր սենյակներում' } },
                    { code: 'ONE_ROOM', labels: { en: 'in one room', ru: 'в одной комнате', hy: 'մեկ սենյակում' } }
                ]
            }
        },
        {
            code: 'HEATING', category: 'BASICS', icon: 'fa-temperature-high', popular: 6, key: true, aspect: 'HEATING_COOLING',
            labels: { en: 'Heating', ru: 'Отопление', hy: 'Ջեռուցում' },
            absent: { en: 'No heating', ru: 'Нет отопления', hy: 'Ջեռուցում չկա' }
        },
        {
            code: 'PARKING', category: 'OUTDOOR', icon: 'fa-square-parking', popular: 3, key: true, aspect: 'PARKING',
            labels: { en: 'Parking', ru: 'Парковка', hy: 'Կայանատեղի' },
            absent: { en: 'No parking', ru: 'Нет парковки', hy: 'Կայանատեղի չկա' },
            detail: {
                type: 'choice', label: { en: 'Price', ru: 'Цена', hy: 'Գինը' },
                options: [
                    { code: 'FREE', labels: { en: 'free', ru: 'бесплатная', hy: 'անվճար' } },
                    { code: 'PAID', labels: { en: 'paid', ru: 'платная', hy: 'վճարովի' } }
                ]
            }
        },
        { code: 'BALCONY', category: 'OUTDOOR', icon: 'fa-building', popular: 7, key: false, aspect: null, labels: { en: 'Balcony', ru: 'Балкон', hy: 'Պատշգամբ' } },
        { code: 'BBQ_GRILL', category: 'OUTDOOR', icon: 'fa-fire-flame-curved', popular: 11, key: false, aspect: null, labels: { en: 'BBQ grill (mangal)', ru: 'Мангал', hy: 'Մանղալ' } },
        { code: 'MOUNTAIN_VIEW', category: 'OUTDOOR', icon: 'fa-mountain', popular: 12, key: false, aspect: 'VIEW', labels: { en: 'Mountain view', ru: 'Вид на горы', hy: 'Տեսարան դեպի լեռները' } },
        { code: 'BACKUP_POWER', category: 'LOCAL', icon: 'fa-car-battery', popular: 14, key: false, aspect: null, labels: { en: 'Generator / backup power', ru: 'Генератор / резервное питание', hy: 'Գեներատոր' } },
        { code: 'TONIR', category: 'LOCAL', icon: 'fa-bread-slice', popular: 38, key: false, aspect: null, labels: { en: 'Tonir (clay oven)', ru: 'Тандыр (тонир)', hy: 'Թոնիր' } }
    ]
};

export const AMENITY_CATALOG = normalizeCatalog(RAW_AMENITY_CATALOG);
