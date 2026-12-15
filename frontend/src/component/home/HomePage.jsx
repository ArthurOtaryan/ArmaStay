import React, { useState, useEffect, useMemo } from "react";
import { Link, useNavigate } from "react-router-dom";
import RoomResult from "../common/RoomResult";
import RoomSearch from "../common/RoomSearch";
import ApiService from "../../service/ApiService";
import { BRAND_NAME } from "../../branding";
import { HOME_HIGHLIGHTS } from "../../constants/homeHighlights";
import { HOME_REASONS } from "../../constants/homeReasons";
import { CHAT_DRAFT_MAX, saveChatDraft } from "../../service/chatDraft";
import { COPY } from "../../constants/uiCopy";
import { useUiLocale } from "../../context/UiLocaleContext";
import { HOME_TOP_LIMIT } from "../../service/roomSearchQuery";
import StatusNotice from "../common/StatusNotice";
import PriceDropBanner from "../favorites/PriceDropBanner";
import RoomCardSkeleton from "../common/RoomCardSkeleton";
import { HOME_COPY } from "../../constants/homeCopy";
import { labelCity, TOWNS_ABROAD } from "../../constants/geoLabels";
import "../../styles/common.css";
import "../../styles/home.css";

const CATALOG_LIMIT = 200;
// One large tile and four small ones fill the grid exactly.
const DESTINATION_COUNT = 5;

/** Armenian towns with the most stays; each shows the photo of its best rated stay (the list comes sorted). */
export function topDestinations(rooms) {
    const towns = new Map();
    rooms.forEach((room) => {
        if (!room.city || TOWNS_ABROAD.includes(room.city)) {
            return;
        }
        const town = towns.get(room.city) || { city: room.city, count: 0, photo: null };
        town.count += 1;
        town.photo = town.photo || room.roomPhotoUrl || null;
        towns.set(room.city, town);
    });
    return [...towns.values()]
        .filter((town) => town.photo)
        .sort((a, b) => b.count - a.count || a.city.localeCompare(b.city))
        .slice(0, DESTINATION_COUNT);
}

/** Real numbers of the catalog, or null while it is empty. */
export function catalogStats(rooms, total) {
    if (rooms.length === 0) {
        return null;
    }
    const towns = new Set(rooms.filter((room) => room.city && !TOWNS_ABROAD.includes(room.city)).map((room) => room.city));
    const reviews = rooms.reduce((sum, room) => sum + (Number(room.reviewCount) || 0), 0);
    return { stays: Math.max(Number(total) || 0, rooms.length), towns: towns.size, reviews };
}

const HomePage = () => {
    const { t, locale } = useUiLocale();
    const navigate = useNavigate();
    const [tripText, setTripText] = useState('');
    // A host cannot open this chat (ChatRoute).
    const canChat = !ApiService.isLandlord();
    const [topRatedRooms, setTopRatedRooms] = useState([]);
    // The whole catalog, best rated first: the top cards, the towns and the numbers all come from it.
    const [catalog, setCatalog] = useState([]);
    const [catalogTotal, setCatalogTotal] = useState(0);
    const [error, setError] = useState(null);
    const [isLoading, setIsLoading] = useState(true);
    const [reloadToken, setReloadToken] = useState(0);

    useEffect(() => {
        const fetchTopRatedRooms = async () => {
            try {
                setIsLoading(true);
                setError(null);
                const response = await ApiService.searchRooms({
                    sortBy: 'AVG_RATING',
                    sortDirection: 'DESC',
                    limit: CATALOG_LIMIT
                });

                if (response.statusCode === 200) {
                    const list = response.roomList || [];
                    setCatalog(list);
                    setCatalogTotal(response.totalCount || list.length);
                    setTopRatedRooms(list.slice(0, HOME_TOP_LIMIT));
                } else {
                    setError(response.message || 'Failed to fetch rooms');
                }
            } catch (fetchError) {
                console.error('Error fetching rooms:', fetchError);
                setError('Error loading rooms');
            } finally {
                setIsLoading(false);
            }
        };

        fetchTopRatedRooms();
    }, [reloadToken]);

    const destinations = useMemo(() => topDestinations(catalog), [catalog]);
    const stats = useMemo(() => catalogStats(catalog, catalogTotal), [catalog, catalogTotal]);

    const askAssistant = (event) => {
        event.preventDefault();
        const text = tripText.trim();
        if (text) {
            saveChatDraft(text);
            navigate('/chat');
        }
    };

    useEffect(() => {
        document.body.classList.add('page-home');
        return () => document.body.classList.remove('page-home');
    }, []);

    const renderHighlight = (item) => {
        const body = (
            <>
                <img src={item.image} alt="" />
                <div className="service-details">
                    <h3 className="service-title">{t(item.title)}</h3>
                    <p className="service-description">{t(item.description)}</p>
                </div>
            </>
        );
        if (item.to) {
            return (
                <Link key={item.title.en} to={item.to} className="service-card">
                    {body}
                </Link>
            );
        }
        return (
            <div key={item.title.en} className="service-card">
                {body}
            </div>
        );
    };

    return (
        <div className="home">
            <section>
                <header className="header-banner">
                    <div className="overlay"></div>
                    <div className="animated-texts overlay-content">
                        <span className="hero-eyebrow">
                            <span className="hero-eyebrow-dot" aria-hidden="true" />
                            {t(HOME_COPY.eyebrow)}
                        </span>
                        <h1>
                            {t(COPY.home.welcome)} <span className="hotel-brand">{BRAND_NAME}</span>
                        </h1>
                        <h3>{t(COPY.home.tagline)}</h3>
                        <div className="banner-actions">
                            <Link to="/rooms" className="view-rooms-home banner-button" aria-label={t(COPY.home.browse)}>
                                {t(COPY.home.browse)}
                            </Link>
                            <Link to="/map" className="banner-secondary" aria-label={t(COPY.home.map)}>
                                {t(COPY.home.map)}
                            </Link>
                        </div>
                        <ul className="hero-trust">
                            {HOME_COPY.trust.map((item) => (
                                <li key={item.en}><i className="fas fa-check" aria-hidden="true"></i>{t(item)}</li>
                            ))}
                        </ul>
                    </div>
                </header>
            </section>

            <div className="home-search-wrap">
                <RoomSearch />
            </div>

            <div className="home-price-drop-wrap">
                <PriceDropBanner />
            </div>

            {stats && (
                <ul className="home-stats" aria-label={BRAND_NAME}>
                    <li><strong>{stats.stays}</strong><span>{t(HOME_COPY.statStays)}</span></li>
                    <li><strong>{stats.towns}</strong><span>{t(HOME_COPY.statTowns)}</span></li>
                    <li><strong>{stats.reviews}</strong><span>{t(HOME_COPY.statReviews)}</span></li>
                </ul>
            )}

            {destinations.length > 0 && (
                <section className="home-destinations" aria-labelledby="home-dest-title">
                    <div className="home-section-head">
                        <div>
                            <h2 id="home-dest-title">{t(HOME_COPY.destTitle)}</h2>
                            <p>{t(HOME_COPY.destLead)}</p>
                        </div>
                    </div>
                    <ul className="home-dest-grid">
                        {destinations.map((town) => (
                            <li key={town.city}>
                                <Link to={`/rooms?city=${encodeURIComponent(town.city)}`} className="home-dest-card">
                                    <img src={town.photo} alt="" loading="lazy" />
                                    <span className="home-dest-label">
                                        <strong>{labelCity(town.city, locale)}</strong>
                                        <span>{t(HOME_COPY.destCount, town.count)}</span>
                                    </span>
                                </Link>
                            </li>
                        ))}
                    </ul>
                </section>
            )}

            {canChat && (
                <form className="home-ask" onSubmit={askAssistant}>
                    <span className="home-ask-kicker"><i className="fas fa-wand-magic-sparkles" aria-hidden="true"></i> {t(HOME_COPY.askKicker)}</span>
                    <label htmlFor="home-ask-text">{t(COPY.home.askTitle)}</label>
                    <div className="home-ask-row">
                        <input
                            id="home-ask-text"
                            type="text"
                            value={tripText}
                            maxLength={CHAT_DRAFT_MAX}
                            placeholder={t(COPY.home.askPlaceholder)}
                            onChange={(event) => setTripText(event.target.value)}
                        />
                        <button type="submit" disabled={!tripText.trim()}>{t(COPY.home.askButton)}</button>
                    </div>
                    <div className="home-ask-ideas">
                        {HOME_COPY.askIdeas.map((idea) => (
                            <button type="button" key={idea.en} className="home-ask-idea" onClick={() => setTripText(t(idea))}>
                                {t(idea)}
                            </button>
                        ))}
                    </div>
                    {!ApiService.isAuthenticated() && <p>{t(COPY.home.askHint)}</p>}
                </form>
            )}

            <section className="home-why" aria-labelledby="home-why-title">
                <h2 id="home-why-title">{t(COPY.home.whyTitle)}</h2>
                <ul>
                    {HOME_REASONS.map((reason) => (
                        <li key={reason.id}>
                            <i className={`fas ${reason.icon}`} aria-hidden="true"></i>
                            <h3>{t(reason.title)}</h3>
                            <p>{t(reason.text)}</p>
                            <Link to={reason.to()} aria-label={`${t(COPY.home.whyOpen)}: ${t(reason.title)}`}>{t(COPY.home.whyOpen)}</Link>
                        </li>
                    ))}
                </ul>
            </section>

            <section className="top-rated-rooms">
                <div className="home-section-head">
                    <div>
                        <h2>{t(COPY.home.top)}</h2>
                        <p>{t(HOME_COPY.topLead)}</p>
                    </div>
                    <Link to="/rooms?sort=rating" className="home-see-all">
                        {t(HOME_COPY.seeAll)} <span aria-hidden="true">→</span>
                    </Link>
                </div>
                {isLoading && <RoomCardSkeleton count={HOME_TOP_LIMIT} label={t(COPY.home.loading)} />}
                {error && (
                    <StatusNotice
                        kind="error"
                        title={error}
                        actionLabel={t(COPY.home.retry)}
                        onAction={() => setReloadToken((token) => token + 1)}
                    />
                )}
                {!isLoading && !error && topRatedRooms.length === 0 && (
                    <StatusNotice kind="empty" title={t(COPY.home.empty)} />
                )}
                {!isLoading && !error && topRatedRooms.length > 0 && (
                    <RoomResult roomSearchResults={topRatedRooms} />
                )}
            </section>

            <h2 className="home-services">{t(COPY.home.services)}</h2>

            <section className="service-section">
                {HOME_HIGHLIGHTS.map((item) => renderHighlight(item))}
            </section>
        </div>
    );
}

export default HomePage;
