import React from 'react';
import { COPY } from '../../constants/uiCopy';
import { useMoney } from '../../context/FxRatesContext';
import { useUiLocale } from '../../context/UiLocaleContext';

/** How much the accepted event prices add to the stay (before any group discount). */
export const eventExtra = (reasons) => reasons.reduce(
    (cents, reason) => cents + Math.round(Number(reason.price) * 100) - Math.round(Number(reason.basePrice) * 100), 0) / 100;

/** The events behind the higher prices, each once. */
export const eventTitles = (reasons) => [...new Set(reasons.map((reason) => reason.eventTitle).filter(Boolean))].join('; ');

/**
 * Why some of the chosen nights cost more: for each night, the usual price, the price the host accepted and the event.
 * Rendered only for nights that really have an accepted event price.
 */
const EventPriceReasons = ({ reasons }) => {
    const { t } = useUiLocale();
    const { formatMoney } = useMoney();
    if (!Array.isArray(reasons) || reasons.length === 0) {
        return null;
    }
    return (
        <div className="stay-demand event-price-reasons" role="note">
            <p><strong>{t(COPY.demand.whyHigher)}</strong></p>
            <ul>
                {reasons.map((reason) => (
                    <li key={reason.date}>
                        {reason.date}: {formatMoney(reason.basePrice)} → <strong>{formatMoney(reason.price)}</strong> (+{reason.percent}%)
                        {reason.eventTitle ? ` — ${reason.eventTitle}` : ''}
                    </li>
                ))}
            </ul>
            <p>{t(COPY.demand.hostAccepted)}</p>
        </div>
    );
};

export default EventPriceReasons;
