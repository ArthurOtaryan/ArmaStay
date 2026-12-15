import React, { useEffect, useState } from 'react';
import { FAVORITE_NOTICE_EVENT } from '../../service/favoriteIntent';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import '../../styles/favorites.css';

const SHOW_MS = 5000;

/** Says what happened to the place the guest wanted to save before signing in. */
const FavoriteNotice = () => {
    const { t } = useUiLocale();
    const [notice, setNotice] = useState(null);

    useEffect(() => {
        const show = (event) => setNotice({ saved: Boolean(event.detail?.saved) });
        window.addEventListener(FAVORITE_NOTICE_EVENT, show);
        return () => window.removeEventListener(FAVORITE_NOTICE_EVENT, show);
    }, []);

    useEffect(() => {
        if (!notice) {
            return undefined;
        }
        const timer = window.setTimeout(() => setNotice(null), SHOW_MS);
        return () => window.clearTimeout(timer);
    }, [notice]);

    return notice && (
        <p className="favorite-notice" role="status">
            {notice.saved ? '❤️ ' : ''}{t(notice.saved ? COPY.favorites.savedNotice : COPY.favorites.failed)}
        </p>
    );
};

export default FavoriteNotice;
