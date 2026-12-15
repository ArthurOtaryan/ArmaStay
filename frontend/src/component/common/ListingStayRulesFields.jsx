import React from 'react';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';

const ListingStayRulesFields = ({ values, onChange }) => {
    const { t } = useUiLocale();
    return (
    <>
        <div className="form-group">
            <label>{t(COPY.listing.minNights)}</label>
            <input
                type="number"
                name="minNights"
                min="1"
                value={values.minNights}
                onChange={onChange}
            />
        </div>
        <div className="form-group">
            <label>{t(COPY.listing.checkInTime)}</label>
            <input type="time" name="checkInTime" value={values.checkInTime} onChange={onChange} />
        </div>
        <div className="form-group">
            <label>{t(COPY.listing.checkOutTime)}</label>
            <input type="time" name="checkOutTime" value={values.checkOutTime} onChange={onChange} />
        </div>
        <div className="form-group">
            <label>{t(COPY.listing.cancelPolicy)}</label>
            <select name="cancellationPolicy" value={values.cancellationPolicy} onChange={onChange}>
                <option value="FLEXIBLE">{t(COPY.policy.FLEXIBLE)}</option>
                <option value="MODERATE">{t(COPY.policy.MODERATE)}</option>
                <option value="STRICT">{t(COPY.policy.STRICT)}</option>
            </select>
        </div>
        <div className="form-group">
            <label>{t(COPY.listing.deposit)}</label>
            <input
                type="number"
                name="securityDeposit"
                min="0"
                step="0.01"
                value={values.securityDeposit}
                onChange={onChange}
            />
            <p className="landlord-subtitle">{t(COPY.listing.depositHint)}</p>
        </div>
    </>
    );
};

export default ListingStayRulesFields;
