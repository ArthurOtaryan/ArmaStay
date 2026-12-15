import React, { useEffect, useState } from 'react';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import { byPopularity, label, loadAmenityCatalog } from '../../service/amenityCatalog';
import '../../styles/amenities.css';

const POPULAR = 6;

export function parseAmenityFilter(value) {
    return String(value || '').split(',').map((code) => code.trim()).filter(Boolean);
}

/**
 * Search filters (AMN-4): the popular amenities as chips, the rest behind "More amenities". Several chips = AND.
 * value / onChange use the URL form "WIFI,PARKING".
 */
const AmenityFilterChips = ({ value, onChange, catalog: givenCatalog }) => {
    const { locale, t } = useUiLocale();
    const [catalog, setCatalog] = useState(givenCatalog || null);
    const [expanded, setExpanded] = useState(false);

    useEffect(() => {
        if (givenCatalog) {
            setCatalog(givenCatalog);
            return undefined;
        }
        let alive = true;
        loadAmenityCatalog().then((loaded) => alive && setCatalog(loaded)).catch(() => {});
        return () => {
            alive = false;
        };
    }, [givenCatalog]);

    if (!catalog || catalog.amenities.length === 0) {
        return null;
    }
    const selected = parseAmenityFilter(value);
    const ordered = byPopularity(catalog.amenities);
    const shown = expanded
        ? ordered
        : ordered.filter((amenity, index) => index < POPULAR || selected.includes(amenity.code));
    const toggle = (code) => {
        const next = selected.includes(code) ? selected.filter((item) => item !== code) : [...selected, code];
        onChange(next.join(','));
    };

    return (
        <div className="filter-group filter-group--amenities">
            <span className="filter-legend">{t(COPY.amenities.filter)}</span>
            <div className="amenity-filter-chips" role="group" aria-label={t(COPY.amenities.filter)}>
                {shown.map((amenity) => (
                    <button
                        key={amenity.code}
                        type="button"
                        className={`amenity-chip ${selected.includes(amenity.code) ? 'on' : ''}`}
                        aria-pressed={selected.includes(amenity.code)}
                        onClick={() => toggle(amenity.code)}
                    >
                        <i className={`fa-solid ${amenity.icon}`} aria-hidden="true" /> {label(amenity.labels, locale)}
                    </button>
                ))}
                {ordered.length > POPULAR && (
                    <button type="button" className="ghost-btn amenity-more" onClick={() => setExpanded((open) => !open)}>
                        {expanded ? t(COPY.amenities.fewerFilters) : t(COPY.amenities.moreFilters)}
                    </button>
                )}
            </div>
        </div>
    );
};

export default AmenityFilterChips;
