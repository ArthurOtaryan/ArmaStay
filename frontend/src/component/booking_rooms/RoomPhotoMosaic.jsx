import React, { useCallback, useEffect, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';

const PHOTO_FALLBACK = 'https://via.placeholder.com/1200x800?text=Photo';

const onPhotoError = (event) => {
    event.currentTarget.onerror = null;
    event.currentTarget.src = PHOTO_FALLBACK;
};

/**
 * Room page photos: a mosaic of up to five photos on wide screens, a swipeable strip on phones, and a full-screen
 * viewer (arrows, keyboard, thumbnails) for all of them.
 */
const RoomPhotoMosaic = ({ photos, title }) => {
    const { t } = useUiLocale();
    const [viewer, setViewer] = useState(null);
    const [stripIndex, setStripIndex] = useState(0);
    const stripRef = useRef(null);
    const total = photos.length;

    const close = useCallback(() => setViewer(null), []);
    const step = useCallback((delta) => {
        setViewer((index) => (index === null ? index : (index + delta + total) % total));
    }, [total]);

    useEffect(() => {
        if (viewer === null) {
            return undefined;
        }
        const onKey = (event) => {
            if (event.key === 'Escape') {
                close();
            } else if (event.key === 'ArrowRight') {
                step(1);
            } else if (event.key === 'ArrowLeft') {
                step(-1);
            }
        };
        document.addEventListener('keydown', onKey);
        document.body.classList.add('nav-open');
        return () => {
            document.removeEventListener('keydown', onKey);
            document.body.classList.remove('nav-open');
        };
    }, [viewer, close, step]);

    if (total === 0) {
        return null;
    }

    const tiles = photos.slice(0, 5);
    const onStripScroll = () => {
        const strip = stripRef.current;
        if (strip && strip.clientWidth > 0) {
            setStripIndex(Math.round(strip.scrollLeft / strip.clientWidth));
        }
    };

    return (
        <>
            <div className={`rd-mosaic rd-mosaic-${tiles.length}`} ref={stripRef} onScroll={onStripScroll}>
                {tiles.map((url, index) => (
                    <button
                        type="button"
                        key={`${url}-${index}`}
                        className="rd-mosaic-tile"
                        onClick={() => setViewer(index)}
                        aria-label={t(COPY.booking.photoN, index + 1)}
                    >
                        <img src={url} alt={index === 0 ? title : ''} loading={index === 0 ? 'eager' : 'lazy'} onError={onPhotoError} />
                    </button>
                ))}
            </div>
            <div className="rd-mosaic-bar">
                <span className="rd-mosaic-counter" aria-hidden="true">{Math.min(stripIndex + 1, tiles.length)} / {total}</span>
                {total > 1 && (
                    <button type="button" className="rd-mosaic-all" onClick={() => setViewer(0)}>
                        <i className="fas fa-th" aria-hidden="true"></i> {t(COPY.booking.showAllPhotos, total)}
                    </button>
                )}
            </div>

            {viewer !== null && createPortal(
                <div className="rd-viewer" role="dialog" aria-modal="true" aria-label={title}>
                    <div className="rd-viewer-top">
                        <span className="rd-viewer-count">{viewer + 1} / {total}</span>
                        <button type="button" className="rd-viewer-close" onClick={close} aria-label={t(COPY.booking.closePhotos)}>
                            <i className="fas fa-times" aria-hidden="true"></i>
                        </button>
                    </div>
                    <div className="rd-viewer-stage" onClick={(event) => event.target === event.currentTarget && close()}>
                        {total > 1 && (
                            <button type="button" className="rd-viewer-nav prev" onClick={() => step(-1)} aria-label={t(COPY.booking.prevPhoto)}>
                                <i className="fas fa-chevron-left" aria-hidden="true"></i>
                            </button>
                        )}
                        <img key={viewer} className="rd-viewer-photo" src={photos[viewer]} alt={`${title} ${viewer + 1}`} onError={onPhotoError} />
                        {total > 1 && (
                            <button type="button" className="rd-viewer-nav next" onClick={() => step(1)} aria-label={t(COPY.booking.nextPhoto)}>
                                <i className="fas fa-chevron-right" aria-hidden="true"></i>
                            </button>
                        )}
                    </div>
                    {total > 1 && (
                        <div className="rd-viewer-thumbs">
                            {photos.map((url, index) => (
                                <button
                                    type="button"
                                    key={`${url}-${index}`}
                                    className={`rd-viewer-thumb${index === viewer ? ' active' : ''}`}
                                    onClick={() => setViewer(index)}
                                    aria-label={t(COPY.booking.photoN, index + 1)}
                                >
                                    <img src={url} alt="" loading="lazy" onError={onPhotoError} />
                                </button>
                            ))}
                        </div>
                    )}
                </div>,
                document.body
            )}
        </>
    );
};

export default RoomPhotoMosaic;
