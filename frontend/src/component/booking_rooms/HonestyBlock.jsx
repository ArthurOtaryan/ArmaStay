import React, { useCallback } from 'react';
import ApiService from '../../service/ApiService';
import { BlockError, BlockSkeleton, useBlockData } from '../common/BlockState';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';

/** Ring 0–100: green from 80, amber from 50, red below. */
export const HonestyRing = ({ value, label }) => {
    const tone = value >= 80 ? 'good' : value >= 50 ? 'mid' : 'bad';
    return (
        <div className={`honesty-ring honesty-ring-${tone}`} style={{ '--honesty-value': value }} role="img" aria-label={`${label}: ${value}/100`}>
            <span>{value}</span>
        </div>
    );
};

/**
 * "Promises and reviews": listing promises confirmed by guests (green) and the ones guests contradict (red),
 * with word-for-word quotes and the host's reply. Only the published part; nothing when there is no report.
 */
const HonestyBlock = ({ roomId }) => {
    const { locale, t } = useUiLocale();
    const request = useCallback(() => ApiService.getHonesty(roomId, locale), [roomId, locale]);
    const { data: view, state, retry } = useBlockData(request);

    const confirmed = view?.confirmed || [];
    const contradicted = view?.contradicted || [];
    if (state === 'loading') {
        return <BlockSkeleton />;
    }
    if (state === 'failed') {
        return <BlockError title={t(COPY.common.honestyFailed)} onRetry={retry} />;
    }
    if (confirmed.length === 0 && contradicted.length === 0) {
        return null;
    }
    const index = view.honestyIndex;

    return (
        <section className="honesty-block" aria-label={t(COPY.honesty.title)}>
            <div className="honesty-head">
                <h3>{t(COPY.honesty.title)}</h3>
                {index !== null && index !== undefined && (
                    <div className="honesty-index" title={t(COPY.honesty.indexHint)}>
                        <HonestyRing value={index} label={t(COPY.honesty.index)} />
                        <span>{t(COPY.honesty.index)}</span>
                    </div>
                )}
            </div>
            {confirmed.length > 0 && (
                <div className="honesty-confirmed">
                    <h4>{t(COPY.honesty.confirmed)}</h4>
                    <ul>
                        {confirmed.map((item) => (
                            <li key={item}>✓ {item}</li>
                        ))}
                    </ul>
                </div>
            )}
            {contradicted.length > 0 && (
                <div className="honesty-contradicted">
                    <h4>{t(COPY.honesty.contradicted)}</h4>
                    {contradicted.map((item) => (
                        <div key={item.aspect} className="honesty-flag">
                            <p className="honesty-flag-text">{item.text}</p>
                            {(item.quotes || []).map((quote) => (
                                <blockquote key={quote}>«{quote}»</blockquote>
                            ))}
                            {item.hostReply && (
                                <p className="honesty-host-reply">
                                    <strong>{t(COPY.honesty.hostReply)}:</strong> {item.hostReply}
                                </p>
                            )}
                        </div>
                    ))}
                </div>
            )}
            <p className="honesty-note">{t(COPY.honesty.note)}</p>
            {view.notIndependent > 0 && (
                <p className="honesty-note">{t(COPY.trust.notIndependent, view.notIndependent)}</p>
            )}
        </section>
    );
};

export default HonestyBlock;
