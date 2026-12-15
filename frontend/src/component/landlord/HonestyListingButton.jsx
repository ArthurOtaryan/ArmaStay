import React, { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import ApiService from '../../service/ApiService';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';

/** "Listing check" button on a listing card, with a badge when guests contradict a promise (and days left if it is a draft). */
const HonestyListingButton = ({ roomId }) => {
    const navigate = useNavigate();
    const { t, locale } = useUiLocale();
    const [report, setReport] = useState(null);

    useEffect(() => {
        let cancelled = false;
        Promise.resolve(ApiService.getLandlordHonesty(roomId, locale))
            .then((response) => {
                if (!cancelled) {
                    setReport(response?.data || null);
                }
            })
            .catch(() => {
                if (!cancelled) {
                    setReport(null);
                }
            });
        return () => {
            cancelled = true;
        };
    }, [roomId, locale]);

    let badge = null;
    if (report?.hasFlags) {
        badge = report.status === 'DRAFT_FOR_HOST' && report.daysUntilPublic !== null && report.daysUntilPublic !== undefined
            ? t(COPY.honesty.badgeDraft, report.daysUntilPublic)
            : t(COPY.honesty.badgeFlags);
    }

    return (
        <button type="button" className="ghost-btn" title={badge || undefined} onClick={() => navigate(`/landlord/listings/${roomId}/honesty`)}>
            {t(COPY.honesty.button)}
            {badge && <span className="honesty-badge">{badge}</span>}
        </button>
    );
};

export default HonestyListingButton;
