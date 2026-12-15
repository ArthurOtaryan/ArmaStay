import React, { useEffect, useRef, useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import ApiService from '../../service/ApiService';
import { rememberFavoriteIntent } from '../../service/favoriteIntent';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import '../../styles/favorites.css';

/**
 * Heart on a card and on the listing page. It changes at once and goes back when the server refuses. Clicks made while
 * a request is running are not lost: the last state the guest chose is sent afterwards. Hidden when favorites are
 * turned off (isFavorite is then absent) and for hosts and admins.
 */
const FavoriteButton = ({ room, variant = 'card' }) => {
    const { t } = useUiLocale();
    const navigate = useNavigate();
    const location = useLocation();
    const initial = room?.isFavorite;
    const [saved, setSaved] = useState(Boolean(initial));
    const [failed, setFailed] = useState(false);
    const [askSignIn, setAskSignIn] = useState(false);
    const server = useRef(Boolean(initial));
    const wanted = useRef(Boolean(initial));
    const busy = useRef(false);
    const mounted = useRef(true);
    const signInButton = useRef(null);

    useEffect(() => {
        mounted.current = true;
        return () => {
            mounted.current = false;
        };
    }, []);

    useEffect(() => {
        if (!busy.current) {
            server.current = Boolean(initial);
            wanted.current = Boolean(initial);
            setSaved(Boolean(initial));
        }
        setFailed(false);
        setAskSignIn(false);
    }, [room?.id, initial]);

    useEffect(() => {
        if (askSignIn) {
            signInButton.current?.focus();
        }
    }, [askSignIn]);

    if (!room?.id || typeof initial !== 'boolean' || ApiService.isAdmin() || ApiService.isLandlord()) {
        return null;
    }

    const sync = async () => {
        if (busy.current) {
            return;
        }
        busy.current = true;
        try {
            while (server.current !== wanted.current) {
                const target = wanted.current;
                // One request at a time: the next one depends on what the guest has chosen meanwhile.
                // eslint-disable-next-line no-await-in-loop
                await (target ? ApiService.addFavorite(room.id) : ApiService.removeFavorite(room.id));
                server.current = target;
            }
        } catch (error) {
            wanted.current = server.current;
            if (mounted.current) {
                setSaved(server.current);
                if (error.response?.status === 401) {
                    setAskSignIn(true);
                } else {
                    setFailed(true);
                }
            }
        } finally {
            busy.current = false;
        }
    };

    const toggle = (event) => {
        event.preventDefault();
        event.stopPropagation();
        setFailed(false);
        if (!ApiService.isAuthenticated()) {
            setAskSignIn(true);
            return;
        }
        wanted.current = !wanted.current;
        setSaved(wanted.current);
        sync();
    };

    const signIn = () => {
        rememberFavoriteIntent(room.id, `${location.pathname}${location.search}`);
        navigate('/login', { state: { from: { pathname: location.pathname, search: location.search } } });
    };

    return (
        <div className={`favorite favorite-${variant}`}>
            <button type="button" className={`favorite-button${saved ? ' is-saved' : ''}`} aria-pressed={saved}
                aria-label={t(saved ? COPY.favorites.remove : COPY.favorites.add)}
                title={t(saved ? COPY.favorites.remove : COPY.favorites.add)} onClick={toggle}>
                <i className={`${saved ? 'fas' : 'far'} fa-heart`} aria-hidden="true"></i>
            </button>
            {failed && <p className="favorite-message" role="alert">{t(COPY.favorites.failed)}</p>}
            {askSignIn && (
                <div className="favorite-message favorite-sign-in" role="dialog" aria-label={t(COPY.favorites.signInTitle)}
                    onKeyDown={(event) => event.key === 'Escape' && setAskSignIn(false)}>
                    <strong>{t(COPY.favorites.signInTitle)}</strong>
                    <p>{t(COPY.favorites.signInHint)}</p>
                    <div>
                        <button type="button" ref={signInButton} className="favorite-primary" onClick={signIn}>{t(COPY.favorites.signIn)}</button>
                        <button type="button" className="favorite-link" onClick={() => setAskSignIn(false)}>{t(COPY.favorites.notNow)}</button>
                    </div>
                </div>
            )}
        </div>
    );
};

export default FavoriteButton;
