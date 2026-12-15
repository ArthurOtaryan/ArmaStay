import React, { useCallback, useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import ApiService from '../../service/ApiService';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import { useMoney } from '../../context/FxRatesContext';
import '../../styles/landlord.css';

const errorText = (error) => error.response?.data?.message || error.message;

/**
 * Host view of event price suggestions: each night with the event, the distance, the source and the
 * old and new price. Nothing changes until the host accepts.
 */
const LandlordPriceSuggestionsPage = () => {
    const { roomId } = useParams();
    const navigate = useNavigate();
    const { t, locale } = useUiLocale();
    const { formatMoney } = useMoney();
    const [suggestions, setSuggestions] = useState([]);
    const [error, setError] = useState('');
    const [loading, setLoading] = useState(true);

    const load = useCallback(async () => {
        try {
            const response = await ApiService.getPriceSuggestions(roomId, locale);
            setSuggestions(response.data || []);
        } catch (loadError) {
            setError(errorText(loadError));
        } finally {
            setLoading(false);
        }
    }, [roomId, locale]);

    useEffect(() => {
        load();
    }, [load]);

    const decide = async (suggestionId, action) => {
        setError('');
        try {
            await ApiService.decidePriceSuggestion(roomId, suggestionId, action);
            await load();
        } catch (decideError) {
            setError(errorText(decideError));
        }
    };

    const acceptAll = async () => {
        setError('');
        try {
            await ApiService.acceptAllPriceSuggestions(roomId);
            await load();
        } catch (acceptError) {
            setError(errorText(acceptError));
        }
    };

    const open = suggestions.filter((item) => item.status === 'SUGGESTED');

    return (
        <div className="landlord-page price-suggestions-page">
            <button type="button" className="ghost-btn" onClick={() => navigate('/landlord')}>
                ← {t(COPY.prices.back)}
            </button>
            <h1>{t(COPY.prices.title)}</h1>
            <p className="price-suggestions-lead">{t(COPY.prices.lead)}</p>
            {error && <p className="error-message">{error}</p>}
            {!loading && suggestions.length === 0 && <p>{t(COPY.prices.empty)}</p>}
            {open.length > 1 && (
                <button type="button" className="landlord-primary-btn" onClick={acceptAll}>
                    {t(COPY.prices.acceptAll)} ({open.length})
                </button>
            )}
            <div className="price-suggestions-list">
                {suggestions.map((item) => (
                    <article key={item.id} className={`price-suggestion price-suggestion-${item.status.toLowerCase()}`}>
                        <div className="price-suggestion-head">
                            <strong>{t(COPY.prices.night)}: {item.stayDate}</strong>
                            <span className="price-suggestion-status">{t(COPY.prices.status[item.status])}</span>
                        </div>
                        <p className="price-suggestion-prices">
                            {t(COPY.prices.base)}: {formatMoney(item.basePrice)} → {t(COPY.prices.suggested)}:{' '}
                            <strong>{formatMoney(item.suggestedPrice)}</strong> (+{item.percent}%)
                        </p>
                        <p className="price-suggestion-reason">
                            {t(COPY.prices.why)}: {item.reasonText}
                            {item.demoEvent && ' [demo]'}
                        </p>
                        {item.status === 'SUGGESTED' && (
                            <div className="price-suggestion-actions">
                                <button type="button" className="landlord-primary-btn" onClick={() => decide(item.id, 'accept')}>
                                    {t(COPY.prices.accept)}
                                </button>
                                <button type="button" className="ghost-btn" onClick={() => decide(item.id, 'reject')}>
                                    {t(COPY.prices.reject)}
                                </button>
                            </div>
                        )}
                    </article>
                ))}
            </div>
        </div>
    );
};

export default LandlordPriceSuggestionsPage;
