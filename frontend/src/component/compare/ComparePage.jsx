import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import ApiService from '../../service/ApiService';
import { bestIndexes, overallWinner, POLICY_RANK, toggleCompare } from '../../service/compareList';
import { COMPARE_COPY } from '../../constants/compareCopy';
import { COPY } from '../../constants/uiCopy';
import { listingStayTitle } from '../../constants/propertyKind';
import { stayGeoLine } from '../../constants/stayGeo';
import { useUiLocale } from '../../context/UiLocaleContext';
import { useMoney } from '../../context/FxRatesContext';
import useCompareIds from './useCompareIds';
import '../../styles/compare.css';

/** Everything one column needs, from the public listing, review and honesty endpoints. */
async function loadListing(id, locale) {
    const [roomRes, reviewsRes, honesty] = await Promise.all([
        ApiService.getRoomById(id),
        ApiService.getRoomReviews(id).catch(() => null),
        ApiService.getHonesty(id, locale).catch(() => null)
    ]);
    const room = roomRes?.room;
    if (!room) throw new Error('not found');
    const ratings = (reviewsRes?.reviewList || []).map((review) => Number(review.rating)).filter((value) => value > 0);
    const avgRating = ratings.length ? ratings.reduce((sum, value) => sum + value, 0) / ratings.length : null;
    const honestyIndex = honesty?.data?.honestyIndex;
    const view = honesty?.data;
    return {
        promises: view ? { confirmed: (view.confirmed || []).length, contradicted: (view.contradicted || []).length } : null,
        room,
        avgRating: avgRating === null ? null : Math.round(avgRating * 10) / 10,
        reviewCount: ratings.length,
        honestyIndex: typeof honestyIndex === 'number' ? honestyIndex : null
    };
}

const ComparePage = () => {
    const { t, locale } = useUiLocale();
    const { formatMoney, formatMoneyPerNight } = useMoney();
    const ids = useCompareIds();
    const [items, setItems] = useState({});

    useEffect(() => {
        let cancelled = false;
        ids.forEach((id) => {
            setItems((current) => (current[id] ? current : { ...current, [id]: { state: 'loading' } }));
            loadListing(id, locale)
                .then((data) => !cancelled && setItems((current) => ({ ...current, [id]: { state: 'ready', ...data } })))
                .catch(() => !cancelled && setItems((current) => ({ ...current, [id]: { state: 'failed' } })));
        });
        return () => {
            cancelled = true;
        };
    }, [ids.join(','), locale]); // eslint-disable-line react-hooks/exhaustive-deps

    if (ids.length === 0) {
        return (
            <div className="compare-page">
                <h2>{t(COMPARE_COPY.title)}</h2>
                <p className="compare-empty">{t(COMPARE_COPY.empty)}</p>
                <Link className="compare-cta" to="/rooms">{t(COMPARE_COPY.toSearch)}</Link>
            </div>
        );
    }

    const columns = ids.map((id) => ({ id, ...(items[id] || { state: 'loading' }) }));
    const ready = (column) => column.state === 'ready';
    const value = (fn) => columns.map((column) => (ready(column) ? fn(column) : null));
    const num = (raw) => (raw === null || raw === undefined || raw === '' ? null : Number(raw));

    const rows = [
        {
            key: 'price', label: t(COMPARE_COPY.price), direction: 'min',
            values: value((c) => num(c.room.roomPrice)),
            render: (c) => formatMoneyPerNight(c.room.roomPrice)
        },
        {
            key: 'rating', label: t(COMPARE_COPY.rating), direction: 'max',
            values: value((c) => c.avgRating),
            render: (c) => (c.reviewCount ? <>★ {c.avgRating.toFixed(1)} <small>{t(COMPARE_COPY.reviews, c.reviewCount)}</small></> : t(COMPARE_COPY.noReviews))
        },
        {
            key: 'honesty', label: t(COMPARE_COPY.honesty), direction: 'max',
            values: value((c) => c.honestyIndex),
            render: (c) => (c.honestyIndex === null ? t(COMPARE_COPY.honestyNone) : `${c.honestyIndex} / 100`)
        },
        {
            key: 'promises', label: t(COMPARE_COPY.promises), direction: 'min',
            values: value((c) => (c.promises ? c.promises.contradicted : null)),
            render: (c) => (c.promises
                ? <>✓ {c.promises.confirmed} · <span className={c.promises.contradicted ? 'compare-flag' : undefined}>⚠ {c.promises.contradicted}</span></>
                : t(COMPARE_COPY.honestyNone))
        },
        {
            key: 'policy', label: t(COMPARE_COPY.policy), direction: 'max',
            values: value((c) => POLICY_RANK[c.room.cancellationPolicy] ?? null),
            render: (c) => (c.room.cancellationPolicy ? t(COPY.policy[c.room.cancellationPolicy]) : '—')
        },
        {
            key: 'deposit', label: t(COMPARE_COPY.deposit), direction: 'min',
            values: value((c) => num(c.room.securityDeposit) ?? 0),
            render: (c) => (num(c.room.securityDeposit) ? formatMoney(c.room.securityDeposit) : t(COMPARE_COPY.none))
        },
        {
            key: 'protection', label: t(COMPARE_COPY.protection), direction: 'max',
            values: value((c) => (c.room.eventProtection ? 1 : 0)),
            render: (c) => (c.room.eventProtection ? `🛡 ${t(COMPARE_COPY.yes)}` : t(COMPARE_COPY.no))
        },
        {
            key: 'amenities', label: t(COMPARE_COPY.amenities), direction: 'max',
            values: value((c) => (c.room.amenities || []).length),
            render: (c) => (c.room.amenities || []).length
        },
        {
            key: 'guests', label: t(COMPARE_COPY.guests), direction: 'max',
            values: value((c) => (c.room.maxAdults || 0) + (c.room.maxChildren || 0)),
            render: (c) => (c.room.maxAdults || 0) + (c.room.maxChildren || 0)
        },
        {
            key: 'minNights', label: t(COMPARE_COPY.minNights), direction: 'min',
            values: value((c) => num(c.room.minNights) ?? 1),
            render: (c) => num(c.room.minNights) ?? 1
        },
        {
            key: 'place', label: t(COMPARE_COPY.place), direction: null,
            values: [],
            render: (c) => stayGeoLine(c.room, locale) || c.room.city || '—'
        }
    ].map((row) => ({ ...row, winners: row.direction ? bestIndexes(row.values, row.direction) : [] }));

    const winner = overallWinner(rows.map((row) => row.winners), columns.filter(ready).length === columns.length ? columns.length : 0);

    return (
        <div className="compare-page">
            <h2>{t(COMPARE_COPY.title)}</h2>
            <p className="compare-hint">{t(COMPARE_COPY.hint)}</p>
            <div className="compare-scroll">
                <table className="compare-table">
                    <thead>
                        <tr>
                            <th scope="col" aria-hidden="true"></th>
                            {columns.map((column, index) => (
                                <th scope="col" key={column.id} className={index === winner ? 'compare-winner' : undefined}>
                                    {index === winner && <span className="compare-winner-badge">🏆 {t(COMPARE_COPY.winner)}</span>}
                                    {ready(column) ? (
                                        <>
                                            <img className="compare-photo" src={column.room.roomPhotoUrl} alt="" />
                                            <Link to={`/room-details-book/${column.id}`} className="compare-name">{listingStayTitle(column.room, locale)}</Link>
                                        </>
                                    ) : (
                                        <span className="compare-status">{t(column.state === 'failed' ? COMPARE_COPY.failed : COMPARE_COPY.loading)}</span>
                                    )}
                                    <button type="button" className="compare-remove" onClick={() => toggleCompare(column.id)}>{t(COMPARE_COPY.remove)}</button>
                                </th>
                            ))}
                        </tr>
                    </thead>
                    <tbody>
                        {rows.map((row) => (
                            <tr key={row.key}>
                                <th scope="row">{row.label}</th>
                                {columns.map((column, index) => (
                                    <td key={column.id} className={row.winners.includes(index) ? 'compare-best' : undefined}>
                                        {ready(column) ? row.render(column) : '…'}
                                    </td>
                                ))}
                            </tr>
                        ))}
                    </tbody>
                </table>
            </div>
        </div>
    );
};

export default ComparePage;
