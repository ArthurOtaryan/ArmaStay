import React, { useCallback } from 'react';
import { Link } from 'react-router-dom';
import ApiService from '../../service/ApiService';
import { safeHref } from '../../service/safeUrl';
import { BlockError, BlockSkeleton, useBlockData } from '../common/BlockState';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import { useMoney } from '../../context/FxRatesContext';
import { isoDay } from './StayDemandNotice';

const ICONS = { GREEN: 'fa-check-circle', YELLOW: 'fa-exclamation-circle', RED: 'fa-exclamation-triangle' };

/**
 * Words for a traffic-light colour (the colour is never the only signal: icon + text).
 * cheaperPct: how much cheaper than similar listings, when known (full answer only).
 */
export function fairnessLabel(color, deviationPct, cheaperPct, t) {
    if (color === 'YELLOW') {
        return t(COPY.priceFairness.yellow, deviationPct);
    }
    if (color === 'RED') {
        return t(COPY.priceFairness.red, deviationPct);
    }
    return cheaperPct > 0 ? t(COPY.priceFairness.greenCheaper, cheaperPct) : t(COPY.priceFairness.green);
}

export const FairnessIcon = ({ color }) => (
    <i className={`fas ${ICONS[color] || ICONS.GREEN} price-fairness-icon price-fairness-${String(color).toLowerCase()}`} aria-hidden="true" />
);

/** "YYYY-MM-DD" as a local Date (new Date("YYYY-MM-DD") would be UTC midnight). */
function localDate(value) {
    const [year, month, day] = value.split('-').map(Number);
    return new Date(year, month - 1, day);
}

/**
 * Price traffic light on the listing page: badge next to the stay price, "Why this price" (reasons with the event
 * source) and "How to pay less" (calmer dates the guest can pick, similar cheaper listings). Deterministic, no AI.
 */
const PriceFairnessBlock = ({ roomId, checkInDate, checkOutDate, adults, onPickDates }) => {
    const { locale, t } = useUiLocale();
    const { formatMoney, formatMoneyPerNight } = useMoney();
    const hasDates = Boolean(roomId && checkInDate && checkOutDate && checkOutDate > checkInDate);
    const checkIn = hasDates ? isoDay(checkInDate) : null;
    const checkOut = hasDates ? isoDay(checkOutDate) : null;
    const request = useCallback(() => ApiService.getPriceFairness(roomId, checkIn, checkOut, adults || 1, locale),
        [roomId, checkIn, checkOut, adults, locale]);
    const { data: fairness, state, retry } = useBlockData(hasDates ? request : null);

    if (state === 'loading') {
        return <BlockSkeleton lines={2} />;
    }
    if (state === 'failed') {
        return <BlockError title={t(COPY.common.priceCheckFailed)} onRetry={retry} />;
    }
    if (!fairness) {
        return null;
    }
    if (!fairness.enoughData || !fairness.color) {
        return <p className="price-fairness-nodata">{fairness.note || t(COPY.priceFairness.noData)}</p>;
    }

    const color = fairness.color;
    const deviationPct = Math.round((fairness.deviation || 0) * 100);
    const cheaperPct = fairness.market && fairness.market.gap < 0 ? Math.round(-fairness.market.gap * 100) : 0;
    const reasons = fairness.reasons || [];
    const dates = fairness.cheaperDates || [];
    const listings = fairness.cheaperListings || [];

    return (
        <div className={`price-fairness price-fairness-box-${color.toLowerCase()}`}>
            <p className="price-fairness-badge" aria-label={t(COPY.priceFairness.title)}>
                <FairnessIcon color={color} /> <strong>{fairnessLabel(color, deviationPct, cheaperPct, t)}</strong>
            </p>
            <details className="price-fairness-details">
                <summary>{t(COPY.priceFairness.why)}</summary>
                {reasons.length === 0 ? (
                    <p>{t(COPY.priceFairness.usualReason)}</p>
                ) : (
                    <ul>
                        {reasons.map((reason) => (
                            <li key={reason.code}>
                                {reason.text}
                                {reason.details?.sourceUrl && (
                                    <>
                                        {' '}
                                        <a href={safeHref(reason.details.sourceUrl)} target="_blank" rel="noopener noreferrer">
                                            {t(COPY.priceFairness.source)}
                                        </a>
                                    </>
                                )}
                                {reason.details?.demo && <span className="price-fairness-muted"> ({t(COPY.priceFairness.demoEvent)})</span>}
                            </li>
                        ))}
                    </ul>
                )}
                <p className="price-fairness-muted">{t(COPY.priceFairness.method)}</p>
            </details>
            {(dates.length > 0 || listings.length > 0) && (
                <details className="price-fairness-details">
                    <summary>{t(COPY.priceFairness.howCheaper)}</summary>
                    {dates.length > 0 && (
                        <ul>
                            {dates.map((option) => (
                                <li key={option.checkIn}>
                                    <button
                                        type="button"
                                        className="price-fairness-link"
                                        onClick={() => onPickDates && onPickDates(localDate(option.checkIn), localDate(option.checkOut))}
                                    >
                                        {t(COPY.priceFairness.shiftDates, option.checkIn, option.checkOut, formatMoney(option.saving))}
                                    </button>
                                </li>
                            ))}
                        </ul>
                    )}
                    {listings.length > 0 && (
                        <>
                            <p className="price-fairness-subtitle">{t(COPY.priceFairness.similar)}</p>
                            <ul>
                                {listings.map((listing) => (
                                    <li key={listing.roomId}>
                                        <Link to={`/room-details-book/${listing.roomId}`}>{listing.name || `#${listing.roomId}`}</Link>
                                        {' · '}{formatMoneyPerNight(listing.perNight)}
                                        {listing.distanceKm != null && <> · {t(COPY.priceFairness.kmAway, listing.distanceKm)}</>}
                                    </li>
                                ))}
                            </ul>
                        </>
                    )}
                </details>
            )}
        </div>
    );
};

export default PriceFairnessBlock;
