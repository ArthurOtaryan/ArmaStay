import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import ApiService from '../../service/ApiService';
import { BlockSkeleton } from '../common/BlockState';
import { COPY } from '../../constants/uiCopy';
import { DATE_LOCALES } from '../../constants/uiLocale';
import { useUiLocale } from '../../context/UiLocaleContext';
import { useMoney } from '../../context/FxRatesContext';
import '../../styles/favorites.css';

const NOTE_MAX = 200;

// Chromium has no Armenian month names and silently falls back to English.
const HY_MONTHS = ['հունվարի', 'փետրվարի', 'մարտի', 'ապրիլի', 'մայիսի', 'հունիսի', 'հուլիսի', 'օգոստոսի',
    'սեպտեմբերի', 'հոկտեմբերի', 'նոյեմբերի', 'դեկտեմբերի'];

/** "12 ноября" (with the year when it is not this year). */
export const savedDate = (iso, locale, now = new Date()) => {
    const date = new Date(iso);
    if (Number.isNaN(date.getTime())) {
        return '';
    }
    if (locale === 'hy') {
        const year = date.getFullYear() === now.getFullYear() ? '' : `, ${date.getFullYear()}`;
        return `${HY_MONTHS[date.getMonth()]} ${date.getDate()}${year}`;
    }
    return date.toLocaleDateString(DATE_LOCALES[locale] || DATE_LOCALES.en, {
        day: 'numeric', month: 'long', ...(date.getFullYear() === now.getFullYear() ? {} : { year: 'numeric' })
    });
};

/** Unavailable cards and cards without the value always go last; equal values keep the newest first. */
export const sortFavorites = (cards, sort) => {
    if (sort === 'saved') {
        return cards;
    }
    const value = (card) => {
        const raw = sort === 'price' ? card.price : card.avgRating;
        return card.available && raw !== null && raw !== undefined ? Number(raw) : null;
    };
    return [...cards].sort((a, b) => {
        const [left, right] = [value(a), value(b)];
        if (left === null || right === null) {
            return (left === null ? 1 : 0) - (right === null ? 1 : 0);
        }
        return sort === 'price' ? left - right : right - left;
    });
};

const FavoriteTile = ({ card, onRemove, onNote }) => {
    const { t, locale } = useUiLocale();
    const { formatMoney, formatMoneyPerNight } = useMoney();
    const [editing, setEditing] = useState(false);
    const [text, setText] = useState('');
    const [busy, setBusy] = useState(false);

    const run = async (action, done) => {
        setBusy(true);
        if (await action()) {
            done?.();
        } else {
            setBusy(false);
        }
    };

    const saveNote = () => run(() => onNote(card, text.trim()), () => {
        setEditing(false);
        setBusy(false);
    });

    return (
        <li className={`favorite-tile${card.available ? '' : ' is-unavailable'}`}>
            {card.photoUrl
                ? <img className="favorite-tile-photo" src={card.photoUrl} alt={card.title || ''} loading="lazy" />
                : <div className="favorite-tile-photo" aria-hidden="true" />}
            <div className="favorite-tile-body">
                <h3>{card.title}</h3>
                {card.city && <p className="favorite-muted">{card.city}</p>}
                {card.available ? (
                    <>
                        <p className="favorite-muted">
                            {card.avgRating ? `★ ${Number(card.avgRating).toFixed(1)} (${card.reviewCount})` : t(COPY.favorites.noRating)}
                        </p>
                        {card.price !== null && card.price !== undefined && <p><strong>{formatMoneyPerNight(card.price)}</strong></p>}
                    </>
                ) : <p className="favorite-unavailable">{t(COPY.favorites.unavailable)}</p>}
                {card.available && (card.priceDrop || (card.changes || []).length > 0) && (
                    <ul className="favorite-news">
                        {card.priceDrop && <li>↓ {t(COPY.favorites.priceDrop, formatMoney(card.priceDrop))}</li>}
                        {(card.changes || []).map((change) => (
                            <li key={`${change.kind}-${change.aspect}`} className={change.kind === 'FLAG' ? 'is-flag' : undefined}>
                                {change.kind === 'FLAG' ? '⚠️' : '✔'} {change.text}
                            </li>
                        ))}
                    </ul>
                )}
                <p className="favorite-muted">{t(COPY.favorites.savedOn, savedDate(card.savedAt, locale))}</p>
                {card.note && !editing && <p>«{card.note}»</p>}
                {card.roomId && !editing && (
                    <button type="button" className="favorite-note-edit" onClick={() => { setText(card.note || ''); setEditing(true); }}>
                        {t(card.note ? COPY.favorites.editNote : COPY.favorites.addNote)}
                    </button>
                )}
                {editing && (
                    <div className="favorite-note-form">
                        <textarea value={text} maxLength={NOTE_MAX} placeholder={t(COPY.favorites.notePlaceholder)}
                            aria-label={t(card.note ? COPY.favorites.editNote : COPY.favorites.addNote)}
                            onChange={(event) => setText(event.target.value)} />
                        <div className="favorite-tile-actions">
                            <button type="button" onClick={saveNote} disabled={busy}>{t(COPY.favorites.saveNote)}</button>
                            <button type="button" onClick={() => setEditing(false)} disabled={busy}>{t(COPY.favorites.cancel)}</button>
                        </div>
                    </div>
                )}
                <div className="favorite-tile-actions">
                    {card.available && <Link to={`/room-details-book/${card.roomId}`}>{t(COPY.favorites.open)}</Link>}
                    <button type="button" onClick={() => run(() => onRemove(card))} disabled={busy}
                        aria-label={`${t(COPY.favorites.removeShort)}: ${card.title || ''}`}>
                        {t(COPY.favorites.removeShort)}
                    </button>
                </div>
            </div>
        </li>
    );
};

/** "My favorites" in the profile: cards with a note and what has changed since saving. Hidden when turned off (404). */
const FavoritesSection = () => {
    const { t, locale } = useUiLocale();
    const [cards, setCards] = useState(null);
    const [state, setState] = useState('loading');
    const [actionFailed, setActionFailed] = useState(false);
    const [sort, setSort] = useState('saved');

    const load = useCallback(async () => {
        setState('loading');
        try {
            const response = await ApiService.getFavorites(locale);
            setCards(response?.data || []);
            setState('ready');
        } catch (error) {
            setState(error.response?.status === 404 ? 'off' : 'failed');
        }
    }, [locale]);

    useEffect(() => {
        // Opened from the price-drop banner or email ("/profile#favorites"): bring the list into view once loaded.
        if (state === 'ready' && window.location.hash === '#favorites') {
            const section = document.getElementById('favorites');
            if (section && typeof section.scrollIntoView === 'function') section.scrollIntoView({ behavior: 'smooth' });
        }
    }, [state]);

    useEffect(() => {
        load();
    }, [load]);

    const shown = useMemo(() => sortFavorites(cards || [], sort), [cards, sort]);

    /** Returns whether the server accepted the action; a refused one leaves the card as it was. */
    const act = async (request, change) => {
        setActionFailed(false);
        try {
            const response = await request();
            setCards((current) => change(current || [], response));
            return true;
        } catch (error) {
            setActionFailed(true);
            return false;
        }
    };

    const remove = (card) => act(
        () => (card.roomId ? ApiService.removeFavorite(card.roomId) : ApiService.removeFavoriteEntry(card.id)),
        (current) => current.filter((item) => item.id !== card.id)
    );
    const note = (card, text) => act(
        () => ApiService.saveFavoriteNote(card.roomId, text),
        (current, response) => current.map((item) => (item.id === card.id ? { ...item, note: response?.data?.note || null } : item))
    );

    if (state === 'off') {
        return null;
    }
    return (
        <section className="bookings-section favorites-section" id="favorites" aria-busy={state === 'loading'}>
            <div className="favorites-toolbar">
                <h2>{t(COPY.favorites.title)}</h2>
                {shown.length > 1 && (
                    <label>
                        {t(COPY.favorites.sort)}
                        <select value={sort} onChange={(event) => setSort(event.target.value)}>
                            <option value="saved">{t(COPY.favorites.sortSaved)}</option>
                            <option value="price">{t(COPY.favorites.sortPrice)}</option>
                            <option value="rating">{t(COPY.favorites.sortRating)}</option>
                        </select>
                    </label>
                )}
            </div>
            {state === 'loading' && !cards && <BlockSkeleton />}
            {state === 'failed' && (
                <div role="alert">
                    <p className="profile-empty">{t(COPY.favorites.loadFailed)}</p>
                    <button type="button" className="favorites-retry" onClick={load}>{t(COPY.favorites.retry)}</button>
                </div>
            )}
            {actionFailed && <p className="error-message" role="alert">{t(COPY.favorites.failed)}</p>}
            {state !== 'failed' && cards && cards.length === 0 && <p className="profile-empty">{t(COPY.favorites.empty)}</p>}
            {state !== 'failed' && shown.length > 0 && (
                <ul className="favorites-grid">
                    {shown.map((card) => <FavoriteTile key={card.id} card={card} onRemove={remove} onNote={note} />)}
                </ul>
            )}
        </section>
    );
};

export default FavoritesSection;
