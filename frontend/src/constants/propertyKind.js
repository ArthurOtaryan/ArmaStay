import { t } from './uiLocale';

export const PROPERTY_KIND = {
    HOTEL: 'HOTEL',
    HOUSE: 'HOUSE'
};

export const PRODUCT_KIND_LABELS = {
    HOTEL: { en: 'Hotel room', ru: 'Номер в отеле', hy: 'Հյուրանոցի սենյակ' },
    HOUSE: { en: 'Entire house', ru: 'Дом целиком', hy: 'Ամբողջ տուն' }
};

export const PROPERTY_KIND_OPTIONS = [
    { value: PROPERTY_KIND.HOTEL, ...PRODUCT_KIND_LABELS.HOTEL },
    { value: PROPERTY_KIND.HOUSE, ...PRODUCT_KIND_LABELS.HOUSE }
];

export const ROOM_TYPE_LABELS = {
    Standard: { en: 'Standard', ru: 'Стандарт', hy: 'Ստանդարտ' },
    Deluxe: { en: 'Deluxe', ru: 'Делюкс', hy: 'Դելյուքս' },
    Suite: { en: 'Suite', ru: 'Люкс', hy: 'Լյուքս' },
    House: { en: 'House', ru: 'Дом', hy: 'Տուն' }
};

export function roomTypeLabel(type, locale = 'en') {
    if (!type) {
        return '';
    }
    const entry = ROOM_TYPE_LABELS[type] || ROOM_TYPE_LABELS[String(type)];
    return entry ? t(entry, locale) : String(type);
}

export const HOTEL_ROOM_TYPES = ['Standard', 'Deluxe', 'Suite'];

export const DEFAULT_HOUSE_STAY_RULES = {
    minNights: 3,
    checkInTime: '15:00',
    checkOutTime: '11:00',
    cancellationPolicy: 'FLEXIBLE',
    securityDeposit: '50.00'
};

export function isHouseListing(room) {
    const kind = String(room?.propertyKind || '').toUpperCase();
    if (kind === PROPERTY_KIND.HOUSE) {
        return true;
    }
    if (kind === PROPERTY_KIND.HOTEL) {
        return false;
    }
    return String(room?.roomType || '').toLowerCase() === 'house';
}

export function listingProductLabel(room, locale = 'en') {
    const phrase = isHouseListing(room) ? PRODUCT_KIND_LABELS.HOUSE : PRODUCT_KIND_LABELS.HOTEL;
    return t(phrase, locale);
}

export function listingStayTitle(room, locale = 'en') {
    if (isHouseListing(room)) {
        return room?.hotelName || listingProductLabel(room, locale);
    }
    const hotel = room?.hotelName || listingProductLabel(room, locale);
    const type = roomTypeLabel(room?.roomType, locale);
    return type ? `${hotel} · ${type}` : hotel;
}

export function propertyKindLabel(room, locale = 'en') {
    return listingProductLabel(room, locale);
}

export function toTimeInputValue(value) {
    if (!value) {
        return '';
    }
    const text = String(value);
    return text.length >= 5 ? text.slice(0, 5) : text;
}

export function stayRulesFromRoom(room) {
    if (!isHouseListing(room)) {
        return {
            minNights: '',
            checkInTime: '',
            checkOutTime: '',
            cancellationPolicy: 'FLEXIBLE',
            securityDeposit: ''
        };
    }
    return {
        minNights: room?.minNights ?? DEFAULT_HOUSE_STAY_RULES.minNights,
        checkInTime: toTimeInputValue(room?.checkInTime) || DEFAULT_HOUSE_STAY_RULES.checkInTime,
        checkOutTime: toTimeInputValue(room?.checkOutTime) || DEFAULT_HOUSE_STAY_RULES.checkOutTime,
        cancellationPolicy: room?.cancellationPolicy || DEFAULT_HOUSE_STAY_RULES.cancellationPolicy,
        securityDeposit: room?.securityDeposit != null && room.securityDeposit !== ''
            ? String(room.securityDeposit)
            : DEFAULT_HOUSE_STAY_RULES.securityDeposit
    };
}

export function appendListingKindFields(formData, details) {
    const kind = details.propertyKind || PROPERTY_KIND.HOTEL;
    formData.append('propertyKind', kind);
    if (kind === PROPERTY_KIND.HOUSE) {
        formData.append('roomType', 'House');
        if (details.minNights) {
            formData.append('minNights', details.minNights);
        }
        if (details.checkInTime) {
            formData.append('checkInTime', details.checkInTime);
        }
        if (details.checkOutTime) {
            formData.append('checkOutTime', details.checkOutTime);
        }
        if (details.cancellationPolicy) {
            formData.append('cancellationPolicy', details.cancellationPolicy);
        }
        if (details.securityDeposit !== '' && details.securityDeposit != null) {
            formData.append('securityDeposit', details.securityDeposit);
        }
        return;
    }
    formData.append('roomType', (details.roomType || '').trim());
}
