import React, { useMemo, useState } from 'react';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import {
    isMonthBlocked,
    listRentMonths,
    monthAriaLabel,
    monthKey,
    monthIndex,
    monthShortLabel,
    rangeHasBlocked,
    stayFromMonths
} from '../../service/monthRent';

const MonthRentCalendar = ({ occupiedIso = [], today = new Date(), onChange }) => {
    const { t, locale } = useUiLocale();
    const [start, setStart] = useState(null);
    const [end, setEnd] = useState(null);
    const [gapMessage, setGapMessage] = useState('');
    const months = useMemo(() => listRentMonths(today, 18), [today]);
    const blocked = useMemo(() => {
        const keys = new Set();
        months.forEach(({ year, month }) => {
            if (isMonthBlocked(year, month, occupiedIso, today)) {
                keys.add(monthKey(year, month));
            }
        });
        return keys;
    }, [months, occupiedIso, today]);

    const selectedIndex = (year, month) => {
        if (!start) {
            return false;
        }
        const index = monthIndex(year, month);
        const from = monthIndex(start.year, start.month);
        const to = monthIndex((end || start).year, (end || start).month);
        return index >= Math.min(from, to) && index <= Math.max(from, to);
    };

    const pick = (year, month) => {
        const key = monthKey(year, month);
        if (blocked.has(key)) {
            return;
        }
        const picked = { year, month };
        if (!start || end) {
            setGapMessage('');
            setStart(picked);
            setEnd(null);
            onChange(stayFromMonths(picked));
            return;
        }
        if (rangeHasBlocked(start, picked, blocked)) {
            setGapMessage(t(COPY.booking.monthGap));
            return;
        }
        setGapMessage('');
        setEnd(picked);
        onChange(stayFromMonths(start, picked));
    };

    const groups = [];
    months.forEach((item) => {
        const last = groups[groups.length - 1];
        if (!last || last.year !== item.year) {
            groups.push({ year: item.year, months: [item] });
        } else {
            last.months.push(item);
        }
    });

    return (
        <div className="month-rent-calendar">
            {groups.map((group) => (
                <div key={group.year} className="month-rent-year-block">
                    <p className="month-rent-year">{group.year}</p>
                    <div className="month-rent-grid">
                        {group.months.map(({ year, month }) => {
                            const key = monthKey(year, month);
                            const isBlocked = blocked.has(key);
                            const isSelected = selectedIndex(year, month);
                            return (
                                <button
                                    key={key}
                                    type="button"
                                    className={`month-rent-cell${isBlocked ? ' is-blocked' : ''}${isSelected ? ' is-selected' : ''}`}
                                    disabled={isBlocked}
                                    aria-pressed={isSelected}
                                    aria-label={monthAriaLabel(year, month, locale)}
                                    onClick={() => pick(year, month)}
                                >
                                    {monthShortLabel(year, month, locale)}
                                </button>
                            );
                        })}
                    </div>
                </div>
            ))}
            {gapMessage && <p className="month-rent-gap" role="status">{gapMessage}</p>}
        </div>
    );
};

export default MonthRentCalendar;
