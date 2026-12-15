import React, { useEffect, useState } from 'react';
import ApiService from '../../service/ApiService';
import RoomResult from '../common/RoomResult';
import { labelCity } from '../../constants/geoLabels';
import { ROOM_PAGE_COPY } from '../../constants/roomPageCopy';
import { useUiLocale } from '../../context/UiLocaleContext';

export const SIMILAR_COUNT = 3;

/** Best rated stays in the same town, without the one on screen. Nothing is shown when there are none. */
const SimilarStays = ({ roomId, city }) => {
    const { t, locale } = useUiLocale();
    const [rooms, setRooms] = useState([]);

    useEffect(() => {
        setRooms([]);
        if (!city) {
            return undefined;
        }
        let cancelled = false;
        // Started inside then(): any failure here only hides this block, never the page.
        Promise.resolve()
            .then(() => ApiService.searchRooms({ city, sortBy: 'AVG_RATING', sortDirection: 'DESC', limit: SIMILAR_COUNT + 1 }))
            .then((response) => {
                if (!cancelled) {
                    const others = (response?.roomList || []).filter((room) => String(room.id) !== String(roomId));
                    setRooms(others.slice(0, SIMILAR_COUNT));
                }
            })
            .catch(() => {});
        return () => {
            cancelled = true;
        };
    }, [roomId, city]);

    if (rooms.length === 0) {
        return null;
    }
    return (
        <section className="rd-similar" aria-labelledby="rd-similar-title">
            <h2 id="rd-similar-title">{t(ROOM_PAGE_COPY.similarTitle)}</h2>
            <p className="rd-muted">{t(ROOM_PAGE_COPY.similarLead, labelCity(city, locale))}</p>
            <div className="rd-similar-grid">
                <RoomResult roomSearchResults={rooms} />
            </div>
        </section>
    );
};

export default SimilarStays;
