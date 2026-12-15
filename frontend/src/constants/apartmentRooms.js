import { t } from './uiLocale';

export const APARTMENT_ROOM_OPTIONS = [
    { value: 1, label: '1-room', en: '1-room', ru: '1-комнатная', hy: '1 սենյականոց' },
    { value: 2, label: '2-room', en: '2-room', ru: '2-комнатная', hy: '2 սենյականոց' },
    { value: 3, label: '3-room', en: '3-room', ru: '3-комнатная', hy: '3 սենյականոց' },
    { value: 4, label: '4-room', en: '4-room', ru: '4-комнатная', hy: '4 սենյականոց' }
];

export function apartmentRoomsLabel(count, locale = 'en') {
    const match = APARTMENT_ROOM_OPTIONS.find((option) => option.value === Number(count));
    return match ? t(match, locale) : '';
}
