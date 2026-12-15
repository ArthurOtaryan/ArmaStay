import React, { useState } from 'react';
import ApiService from '../../service/ApiService';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';

/**
 * Host consent to event protection (EVP-3). Saved at once with its own request: it does not change the description, so
 * the listing is not sent back to moderation; the server logs every switch. Applies to bookings made after the switch.
 */
const EventProtectionToggle = ({ roomId, enabled, onChange }) => {
    const { t } = useUiLocale();
    const [saving, setSaving] = useState(false);
    const [message, setMessage] = useState('');

    const toggle = async (next) => {
        setSaving(true);
        setMessage('');
        try {
            const response = await ApiService.setLandlordEventProtection(roomId, next);
            onChange(Boolean(response?.room?.eventProtection ?? next));
            setMessage(t(COPY.eventProtection.saved));
        } catch (error) {
            setMessage(ApiService.apiErrorMessage(error, t(COPY.eventProtection.failed)));
        } finally {
            setSaving(false);
        }
    };

    return (
        <div className="form-group event-protection-toggle">
            <label className="event-protection-switch">
                <input type="checkbox" checked={enabled} disabled={saving} onChange={(e) => toggle(e.target.checked)} />
                {' '}<strong>🛡 {t(COPY.eventProtection.toggle)}</strong>
            </label>
            <ul className="event-protection-rules">
                <li>{t(COPY.eventProtection.ruleCancel)}</li>
                <li>{t(COPY.eventProtection.ruleMove)}</li>
                <li>{t(COPY.eventProtection.ruleScope)}</li>
            </ul>
            {message && <p className="event-protection-message" role="status">{message}</p>}
        </div>
    );
};

export default EventProtectionToggle;
