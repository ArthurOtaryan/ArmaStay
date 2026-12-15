import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import ApiService from '../../service/ApiService';
import { useUiLocale } from '../../context/UiLocaleContext';
import { useMoney } from '../../context/FxRatesContext';
import '../../styles/favorites.css';

export const PRICE_DROP_DISMISSED = 'armastay-price-drop-dismissed';

const COPY_DROP = {
    one: { en: 'A place you saved is now cheaper', ru: 'Жильё из избранного подешевело', hy: 'Պահպանած կացարանը էժանացել է' },
    many: {
        en: (n) => `${n} places you saved are now cheaper`,
        ru: (n) => `Подешевело жильё из избранного: ${n}`,
        hy: (n) => `Պահպանած ${n} կացարան էժանացել է`
    },
    open: { en: 'See prices', ru: 'Посмотреть цены', hy: 'Տեսնել գները' },
    kicker: { en: 'Price drop', ru: 'Цена снизилась', hy: 'Գինն իջել է' },
    was: { en: 'was', ru: 'было', hy: 'էր' },
    more: {
        en: (n) => `and ${n} more`,
        ru: (n) => `и ещё ${n}`,
        hy: (n) => `և ևս ${n}`
    },
    close: { en: 'Hide', ru: 'Скрыть', hy: 'Թաքցնել' }
};

/**
 * On the home page for a signed-in guest: saved places whose price went down since saving. The same news also
 * goes out by email once a day; hiding the banner lasts for this browser session.
 */
const PriceDropBanner = () => {
    const { t, locale } = useUiLocale();
    const { formatMoney, formatMoneyPerNight } = useMoney();
    const [drops, setDrops] = useState([]);
    const [hidden, setHidden] = useState(() => sessionStorage.getItem(PRICE_DROP_DISMISSED) === '1');

    useEffect(() => {
        if (hidden || !ApiService.isAuthenticated() || !ApiService.isUser()) {
            return undefined;
        }
        let cancelled = false;
        Promise.resolve(ApiService.getFavorites(locale))
            .then((response) => {
                if (!cancelled) {
                    setDrops((response?.data || [])
                        .filter((card) => card.available && Number(card.priceDrop) > 0)
                        .sort((a, b) => Number(b.priceDrop) - Number(a.priceDrop)));
                }
            })
            .catch(() => {});
        return () => {
            cancelled = true;
        };
    }, [hidden, locale]);

    if (hidden || drops.length === 0) {
        return null;
    }
    const hide = () => {
        sessionStorage.setItem(PRICE_DROP_DISMISSED, '1');
        setHidden(true);
    };
    // The biggest saving is shown in full; the others are counted.
    const top = drops[0];
    const oldPrice = Number(top.price) + Number(top.priceDrop);
    return (
        <section className="price-drop-banner" role="status">
            {top.photoUrl && (
                <div className="price-drop-photo">
                    <img src={top.photoUrl} alt="" loading="lazy" />
                    <span className="price-drop-badge">−{formatMoney(top.priceDrop)}</span>
                </div>
            )}
            <div className="price-drop-body">
                <span className="price-drop-kicker"><span aria-hidden="true">↓</span> {t(COPY_DROP.kicker)}</span>
                <p className="price-drop-text">{drops.length === 1 ? t(COPY_DROP.one) : t(COPY_DROP.many, drops.length)}</p>
                <p className="price-drop-place">
                    {top.title}{top.city ? ` · ${top.city}` : ''}
                    {drops.length > 1 && <span className="price-drop-more"> {t(COPY_DROP.more, drops.length - 1)}</span>}
                </p>
                {Number.isFinite(oldPrice) && top.price != null && (
                    <p className="price-drop-prices">
                        <strong>{formatMoneyPerNight(top.price)}</strong>
                        <s aria-label={t(COPY_DROP.was)}>{formatMoney(oldPrice)}</s>
                    </p>
                )}
            </div>
            <Link className="price-drop-open" to="/profile#favorites">{t(COPY_DROP.open)} <span aria-hidden="true">→</span></Link>
            <button type="button" className="price-drop-close" onClick={hide} aria-label={t(COPY_DROP.close)}>×</button>
        </section>
    );
};

export default PriceDropBanner;
