import React, { useCallback } from 'react';
import ApiService from '../../service/ApiService';
import { BlockError, BlockSkeleton, useBlockData } from '../common/BlockState';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';

/**
 * AI summary of the reviews: what guests praise and what they complain about.
 * Rendered only when a summary exists (none yet, too few reviews, or the AI provider was unavailable → nothing).
 */
const ReviewSummaryBlock = ({ roomId }) => {
    const { locale, t } = useUiLocale();
    const request = useCallback(() => ApiService.getReviewSummary(roomId, locale), [roomId, locale]);
    const { data: summary, state, retry } = useBlockData(request);

    const praised = summary?.praised || [];
    const complaints = summary?.complaints || [];
    if (state === 'loading') {
        return <BlockSkeleton />;
    }
    if (state === 'failed') {
        return <BlockError title={t(COPY.common.summaryFailed)} onRetry={retry} />;
    }
    if (praised.length === 0 && complaints.length === 0) {
        return null;
    }

    return (
        <section className="review-summary" aria-label={t(COPY.reviewSummary.title)}>
            <h3>{t(COPY.reviewSummary.title)}</h3>
            <div className="review-summary-columns">
                {praised.length > 0 && (
                    <div>
                        <h4>{t(COPY.reviewSummary.praised)}</h4>
                        <ul>{praised.map((point) => <li key={point}>{point}</li>)}</ul>
                    </div>
                )}
                {complaints.length > 0 && (
                    <div>
                        <h4>{t(COPY.reviewSummary.complaints)}</h4>
                        <ul>{complaints.map((point) => <li key={point}>{point}</li>)}</ul>
                    </div>
                )}
            </div>
            <p className="review-summary-note">{t(COPY.reviewSummary.note, summary.reviewCount)}</p>
        </section>
    );
};

export default ReviewSummaryBlock;
