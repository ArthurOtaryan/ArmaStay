import React from 'react';
import { useUiLocale } from '../../context/UiLocaleContext';

const KindChips = ({ value, onChange, options, ariaLabel }) => {
    const { t } = useUiLocale();
    return (
        <div className="kind-chips" role="group" aria-label={ariaLabel}>
            {options.map((option) => {
                const selected = String(value) === String(option.value);
                return (
                    <button
                        type="button"
                        key={option.value === '' ? 'all' : option.value}
                        className={`kind-chip${selected ? ' is-active' : ''}`}
                        aria-pressed={selected}
                        onClick={() => onChange(option.value)}
                    >
                        {t(option)}
                    </button>
                );
            })}
        </div>
    );
};

export default KindChips;
