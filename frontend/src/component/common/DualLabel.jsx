import React from 'react';
import { useUiLocale } from '../../context/UiLocaleContext';

const DualLabel = ({ htmlFor, phrase, className = '' }) => {
    const { t } = useUiLocale();
    return (
        <label htmlFor={htmlFor} className={className}>
            {t(phrase)}
        </label>
    );
};

export default DualLabel;
