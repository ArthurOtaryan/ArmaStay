import React from 'react';
import { Link, useLocation } from 'react-router-dom';
import ApiService from '../../service/ApiService';
import { clearCompare } from '../../service/compareList';
import { COMPARE_COPY } from '../../constants/compareCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import useCompareIds from './useCompareIds';
import '../../styles/compare.css';

/** Floating bar while something is picked for comparison (not on the comparison page itself). */
const CompareBar = () => {
    const { t } = useUiLocale();
    const ids = useCompareIds();
    const location = useLocation();
    if (ids.length === 0 || location.pathname.startsWith('/compare') || ApiService.isAdmin() || ApiService.isLandlord()) {
        return null;
    }
    return (
        <div className="compare-bar" role="region" aria-label={t(COMPARE_COPY.title)}>
            <Link className="compare-bar-open" to="/compare">⇄ {t(COMPARE_COPY.bar, ids.length)}</Link>
            <button type="button" className="compare-bar-clear" onClick={clearCompare}>{t(COMPARE_COPY.clear)}</button>
        </div>
    );
};

export default CompareBar;
