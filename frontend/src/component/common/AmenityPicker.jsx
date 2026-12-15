import React, { useEffect, useMemo, useState } from 'react';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import { byPopularity, label, loadAmenityCatalog, matchesQuery } from '../../service/amenityCatalog';
import '../../styles/amenities.css';

const POPULAR_COUNT = 8;

/** One short note next to a ticked amenity: Wi-Fi speed, free/paid parking, air conditioning in every room or one. */
const DetailInput = ({ amenity, value, onChange, locale }) => {
    const detail = amenity.detail;
    if (!detail) {
        return null;
    }
    const caption = label(detail.label, locale);
    if (detail.type === 'number') {
        return (
            <input
                className="amenity-detail"
                type="number"
                min={detail.min}
                max={detail.max}
                value={value ?? ''}
                placeholder={caption}
                aria-label={`${label(amenity.labels, locale)}: ${caption}`}
                onChange={(event) => onChange(event.target.value)}
            />
        );
    }
    return (
        <select
            className="amenity-detail"
            value={value ?? ''}
            aria-label={`${label(amenity.labels, locale)}: ${caption}`}
            onChange={(event) => onChange(event.target.value)}
        >
            <option value="">{caption}…</option>
            {(detail.options || []).map((option) => (
                <option key={option.code} value={option.code}>{label(option.labels, locale)}</option>
            ))}
        </select>
    );
};

/**
 * Host form (AMN-2): amenities by category with a search box and the popular ones on top.
 * value = {CODE: detail}; detail is '' when there is none.
 */
const AmenityPicker = ({ value = {}, onChange, catalog: givenCatalog }) => {
    const { locale, t } = useUiLocale();
    const [catalog, setCatalog] = useState(givenCatalog || null);
    const [failed, setFailed] = useState(false);
    const [query, setQuery] = useState('');

    useEffect(() => {
        if (givenCatalog) {
            setCatalog(givenCatalog);
            return undefined;
        }
        let alive = true;
        loadAmenityCatalog()
            .then((loaded) => alive && setCatalog(loaded))
            .catch(() => alive && setFailed(true));
        return () => {
            alive = false;
        };
    }, [givenCatalog]);

    const popular = useMemo(() => byPopularity(catalog?.amenities).slice(0, POPULAR_COUNT), [catalog]);
    const visibleGroups = useMemo(() => (catalog?.categories || []).map((category) => ({
        category,
        items: (catalog.amenities || []).filter((amenity) => amenity.category === category.code && matchesQuery(amenity, query))
    })).filter((group) => group.items.length > 0), [catalog, query]);

    if (failed) {
        return <p className="error-message">{t(COPY.amenities.loadFailed)}</p>;
    }
    if (!catalog) {
        return null;
    }

    const toggle = (code) => {
        const next = { ...value };
        if (Object.prototype.hasOwnProperty.call(next, code)) {
            delete next[code];
        } else {
            next[code] = '';
        }
        onChange(next);
    };

    const setDetail = (code, detail) => onChange({ ...value, [code]: detail });
    const isOn = (code) => Object.prototype.hasOwnProperty.call(value, code);
    const count = Object.keys(value).filter((code) => catalog.byCode[code]).length;

    return (
        <fieldset className="amenity-picker">
            <legend>{t(COPY.amenities.title)} <span className="amenity-count">{t(COPY.amenities.selected, count)}</span></legend>
            <p className="amenity-hint">{t(COPY.amenities.pickerHint)}</p>
            <input
                type="search"
                className="amenity-search"
                value={query}
                placeholder={t(COPY.amenities.search)}
                aria-label={t(COPY.amenities.search)}
                onChange={(event) => setQuery(event.target.value)}
            />
            {!query && (
                <div className="amenity-popular" aria-label={t(COPY.amenities.popular)}>
                    <span className="amenity-popular-title">{t(COPY.amenities.popular)}:</span>
                    {popular.map((amenity) => (
                        <button
                            key={amenity.code}
                            type="button"
                            className={`amenity-chip ${isOn(amenity.code) ? 'on' : ''}`}
                            aria-pressed={isOn(amenity.code)}
                            onClick={() => toggle(amenity.code)}
                        >
                            <i className={`fa-solid ${amenity.icon}`} aria-hidden="true" /> {label(amenity.labels, locale)}
                        </button>
                    ))}
                </div>
            )}
            {visibleGroups.length === 0 && <p className="amenity-hint">{t(COPY.amenities.nothingFound)}</p>}
            <div className="amenity-groups">
                {visibleGroups.map(({ category, items }) => (
                    <div key={category.code} className="amenity-group">
                        <h4><i className={`fa-solid ${category.icon}`} aria-hidden="true" /> {label(category.labels, locale)}</h4>
                        {items.map((amenity) => (
                            <div key={amenity.code} className="amenity-row">
                                <label>
                                    <input type="checkbox" checked={isOn(amenity.code)} onChange={() => toggle(amenity.code)} />
                                    <i className={`fa-solid ${amenity.icon}`} aria-hidden="true" />
                                    {' '}{label(amenity.labels, locale)}
                                    {amenity.aspect && (
                                        <span className="amenity-checked" title={t(COPY.amenities.checkedHint)}>✓</span>
                                    )}
                                </label>
                                {isOn(amenity.code) && (
                                    <DetailInput
                                        amenity={amenity}
                                        value={value[amenity.code]}
                                        locale={locale}
                                        onChange={(detail) => setDetail(amenity.code, detail)}
                                    />
                                )}
                            </div>
                        ))}
                    </div>
                ))}
            </div>
        </fieldset>
    );
};

export default AmenityPicker;
