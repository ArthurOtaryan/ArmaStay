import React, { useEffect, useState } from 'react';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import { detailText, label, loadAmenityCatalog, roomAmenitySummary } from '../../service/amenityCatalog';
import '../../styles/amenities.css';

const TOP = 6;

const AmenityItem = ({ amenity, detail, locale }) => {
    const note = detailText(amenity, detail, locale);
    return (
        <li className="amenity-item">
            <i className={`fa-solid ${amenity.icon}`} aria-hidden="true" />
            <span>{label(amenity.labels, locale)}</span>
            {note && <span className="amenity-item-detail">· {note}</span>}
        </li>
    );
};

/**
 * Room page (AMN-3): the six most popular ticked amenities with icons, "Show all N" by category, and an explicit
 * "No air conditioning" only for the key amenities (Wi-Fi, air conditioning, heating, parking).
 */
const AmenitiesSection = ({ amenities, catalog: givenCatalog }) => {
    const { locale, t } = useUiLocale();
    const [catalog, setCatalog] = useState(givenCatalog || null);
    const [showAll, setShowAll] = useState(false);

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

    if (!catalog || !Array.isArray(amenities)) {
        // Older API or the catalog did not load: show nothing rather than a wrong "No Wi-Fi".
        return null;
    }
    const summary = roomAmenitySummary(catalog, amenities, TOP);

    return (
        <section className="rd-section amenities-block" aria-labelledby="amenities-title">
            <h2 id="amenities-title">{t(COPY.amenities.title)}</h2>
            {summary.total === 0 && <p className="amenity-hint">{t(COPY.amenities.none)}</p>}
            {!showAll && summary.total > 0 && (
                <ul className="amenity-top">
                    {summary.top.map((amenity) => (
                        <AmenityItem key={amenity.code} amenity={amenity} detail={summary.ticked[amenity.code]} locale={locale} />
                    ))}
                </ul>
            )}
            {showAll && (
                <div className="amenity-all">
                    {summary.groups.map(({ category, items }) => (
                        <div key={category.code}>
                            <h4>{label(category.labels, locale)}</h4>
                            <ul className="amenity-top">
                                {items.map((amenity) => (
                                    <AmenityItem key={amenity.code} amenity={amenity} detail={summary.ticked[amenity.code]} locale={locale} />
                                ))}
                            </ul>
                        </div>
                    ))}
                </div>
            )}
            {summary.total > 0 && summary.missingKey.length > 0 && (
                <ul className="amenity-missing">
                    {summary.missingKey.map((amenity) => (
                        <li key={amenity.code}>{label(amenity.absent, locale)}</li>
                    ))}
                </ul>
            )}
            {summary.total > TOP && (
                <button type="button" className="ghost-btn" onClick={() => setShowAll((value) => !value)}>
                    {showAll ? t(COPY.amenities.hide) : t(COPY.amenities.showAll, summary.total)}
                </button>
            )}
        </section>
    );
};

export default AmenitiesSection;
