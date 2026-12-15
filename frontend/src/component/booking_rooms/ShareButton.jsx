import React, { useEffect, useState } from 'react';
import { ROOM_PAGE_COPY } from '../../constants/roomPageCopy';
import { useUiLocale } from '../../context/UiLocaleContext';

/** The phone's share sheet when there is one, otherwise the page link goes to the clipboard. */
const ShareButton = ({ title }) => {
    const { t } = useUiLocale();
    const [copied, setCopied] = useState(false);

    useEffect(() => {
        if (!copied) {
            return undefined;
        }
        const timer = setTimeout(() => setCopied(false), 2200);
        return () => clearTimeout(timer);
    }, [copied]);

    const share = async () => {
        const url = window.location.href;
        try {
            if (navigator.share) {
                await navigator.share({ title, url });
                return;
            }
            await navigator.clipboard.writeText(url);
            setCopied(true);
        } catch (ignored) {
            /* the guest closed the share sheet, or the clipboard is not allowed */
        }
    };

    return (
        <span className="rd-share">
            <button type="button" className="rd-share-button" onClick={share}>
                <i className="fas fa-arrow-up-from-bracket" aria-hidden="true"></i> {t(ROOM_PAGE_COPY.share)}
            </button>
            {copied && <span className="rd-share-toast" role="status">{t(ROOM_PAGE_COPY.copied)}</span>}
        </span>
    );
};

export default ShareButton;
