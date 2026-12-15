import React, { useEffect, useState } from 'react';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import { amenityLabel, detailText, loadAmenityCatalog } from '../../service/amenityCatalog';
import '../../styles/amenities.css';

/**
 * Admin moderation card (AMN-2): what the host changed in the amenities since the last approval,
 * so a re-moderated listing is not re-read from scratch. changes = room.amenityChanges from the API.
 */
const AmenityChanges = ({ changes, amenities }) => {
    const { locale, t } = useUiLocale();
    const [catalog, setCatalog] = useState(null);

    useEffect(() => {
        let alive = true;
        loadAmenityCatalog().then((loaded) => alive && setCatalog(loaded)).catch(() => {});
        return () => {
            alive = false;
        };
    }, []);

    if (!changes) {
        return null;
    }
    const name = (row) => (catalog ? amenityLabel(catalog, row.code, locale) : row.label || row.code);
    const plain = (row, value) => (catalog ? detailText(catalog.byCode[row.code], value, locale) : value || '');
    const detail = (row, value) => {
        const text = plain(row, value);
        return text ? ` (${text})` : '';
    };
    const line = (kind, rows, render) => rows && rows.length > 0 && (
        <li className={kind}>
            <strong>{t(COPY.amenities[kind])}:</strong> {rows.map(render).join(', ')}
        </li>
    );

    return (
        <section className="amenity-changes" aria-label={t(COPY.amenities.changesTitle)}>
            <h4>{t(COPY.amenities.changesTitle)}</h4>
            {changes.hasChanges ? (
                <ul>
                    {line('added', changes.added, (row) => name(row) + detail(row, row.detail))}
                    {line('removed', changes.removed, (row) => name(row) + detail(row, row.detail))}
                    {line('changed', changes.changed, (row) => `${name(row)}: ${plain(row, row.fromDetail) || '—'} → ${plain(row, row.detail) || '—'}`)}
                </ul>
            ) : (
                <p className="amenity-hint">{t(COPY.amenities.noChanges)}</p>
            )}
            {amenities && amenities.length > 0 && (
                <p className="amenity-hint">
                    {t(COPY.amenities.title)}: {amenities.map((row) => name(row) + detail(row, row.detail)).join(', ')}
                </p>
            )}
        </section>
    );
};

export default AmenityChanges;
