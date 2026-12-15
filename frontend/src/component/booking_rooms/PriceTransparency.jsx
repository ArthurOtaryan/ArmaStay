import React from 'react';
import { refundSchedule } from '../../service/refundSchedule';
import { formatUiDate } from '../../constants/uiLocale';
import { useUiLocale } from '../../context/UiLocaleContext';
import { useMoney } from '../../context/FxRatesContext';

export const TRANSPARENCY_COPY = {
    noFees: {
        en: 'No hidden fees: the total is everything you pay — no service, cleaning or booking fee.',
        ru: 'Без скрытых сборов: итог — это вся сумма. Нет сервисного сбора, уборки и комиссии за бронь.',
        hy: 'Առանց թաքնված վճարների՝ ընդհանուրը ամբողջ գումարն է։ Սպասարկման, մաքրման կամ ամրագրման վճար չկա։'
    },
    deposit: {
        en: (amount) => `Security deposit ${amount} is not part of this payment.`,
        ru: (amount) => `Залог ${amount} не входит в эту оплату.`,
        hy: (amount) => `Գրավը՝ ${amount}, այս վճարման մեջ չի մտնում։`
    },
    full: {
        en: (date) => `Free cancellation until ${date} — 100% back`,
        ru: (date) => `Бесплатная отмена до ${date} включительно — вернём 100%`,
        hy: (date) => `Անվճար չեղարկում մինչև ${date}՝ 100% վերադարձ`
    },
    half: {
        en: (date) => `Until ${date} — 50% back`,
        ru: (date) => `До ${date} — вернём 50%`,
        hy: (date) => `Մինչև ${date}՝ 50% վերադարձ`
    },
    after: { en: 'Later — no refund', ru: 'Позже — без возврата', hy: 'Ավելի ուշ՝ առանց վերադարձի' },
    none: { en: 'Cancelling now gives no refund', ru: 'Отмена сейчас — без возврата', hy: 'Հիմա չեղարկելիս գումարը չի վերադարձվում' },
    protection: {
        en: 'Event protection: if the event you travel for is cancelled, 100% back whatever the rule.',
        ru: 'Защита событием: если отменят событие, ради которого вы едете, вернём 100% при любых правилах.',
        hy: 'Միջոցառման պաշտպանություն՝ եթե միջոցառումը չեղարկվի, 100% վերադարձ ցանկացած կանոնով։'
    }
};

/** Under the total: what the price includes and exactly what comes back on cancellation, with dates. */
const PriceTransparency = ({ room, checkIn, today }) => {
    const { t, locale } = useUiLocale();
    const { formatMoney } = useMoney();
    if (!room || !checkIn) return null;
    const steps = refundSchedule(room.cancellationPolicy, checkIn, today);
    const deposit = Number(room.securityDeposit) > 0;
    return (
        <ul className="price-transparency">
            <li className="price-transparency-ok">✓ {t(TRANSPARENCY_COPY.noFees)}</li>
            {deposit && <li>🔒 {t(TRANSPARENCY_COPY.deposit, formatMoney(room.securityDeposit))}</li>}
            {steps.length === 0 ? (
                <li className="price-transparency-warn">⚠ {t(TRANSPARENCY_COPY.none)}</li>
            ) : (
                <>
                    {steps.map((step) => (
                        <li key={step.percent} className={step.percent === 100 ? 'price-transparency-ok' : undefined}>
                            ↩ {t(step.percent === 100 ? TRANSPARENCY_COPY.full : TRANSPARENCY_COPY.half, formatUiDate(step.lastDay, locale))}
                        </li>
                    ))}
                    <li className="price-transparency-muted">{t(TRANSPARENCY_COPY.after)}</li>
                </>
            )}
            {room.eventProtection && <li>🛡 {t(TRANSPARENCY_COPY.protection)}</li>}
        </ul>
    );
};

export default PriceTransparency;
