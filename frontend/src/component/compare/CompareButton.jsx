import React, { useState } from 'react';
import ApiService from '../../service/ApiService';
import { toggleCompare } from '../../service/compareList';
import { COMPARE_COPY } from '../../constants/compareCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import useCompareIds from './useCompareIds';
import '../../styles/compare.css';

/** "Compare" toggle on a search card. Hidden for hosts and admins, like the heart. */
const CompareButton = ({ room }) => {
    const { t } = useUiLocale();
    const ids = useCompareIds();
    const [full, setFull] = useState(false);
    if (!room?.id || ApiService.isAdmin() || ApiService.isLandlord()) {
        return null;
    }
    const active = ids.includes(Number(room.id));
    const onClick = () => {
        const changed = toggleCompare(room.id);
        setFull(!changed);
    };
    return (
        <span className="compare-toggle-wrap">
            <button type="button" className={`compare-toggle${active ? ' is-active' : ''}`} aria-pressed={active} onClick={onClick}>
                {active ? '✓ ' : '⇄ '}{t(active ? COMPARE_COPY.added : COMPARE_COPY.add)}
            </button>
            {full && <span className="compare-full" role="status">{t(COMPARE_COPY.full)}</span>}
        </span>
    );
};

export default CompareButton;
