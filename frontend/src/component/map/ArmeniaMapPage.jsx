import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { MapContainer, Marker, Popup, TileLayer, useMap } from 'react-leaflet';
import L from 'leaflet';
import './leafletFix';
import ApiService from '../../service/ApiService';
import { listingProductLabel, listingStayTitle, PROPERTY_KIND } from '../../constants/propertyKind';
import { COPY, MAP_KIND_CHIP_OPTIONS } from '../../constants/uiCopy';
import { labelCity } from '../../constants/geoLabels';
import { useUiLocale } from '../../context/UiLocaleContext';
import { useMoney } from '../../context/FxRatesContext';
import { catalogHref, mapPinKind, mapSearchQuery } from '../../service/mapCatalog';
import KindChips from '../common/KindChips';
import StatusNotice from '../common/StatusNotice';
import { MAP_BOUNDS, MAP_REGIONS, inRegion } from './mapRegions';
import '../../styles/common.css';
import '../../styles/armenia-map.css';
import 'leaflet/dist/leaflet.css';


const hotelPin = L.divIcon({
    className: 'armenia-map-pin',
    html: '<span class="armenia-map-pin-mark hotel" aria-hidden="true"><i class="fas fa-hotel"></i></span>',
    iconSize: [28, 28],
    iconAnchor: [14, 14],
    popupAnchor: [0, -16],
});

const housePin = L.divIcon({
    className: 'armenia-map-pin',
    html: '<span class="armenia-map-pin-mark house" aria-hidden="true"><i class="fas fa-house"></i></span>',
    iconSize: [28, 28],
    iconAnchor: [14, 14],
    popupAnchor: [0, -16],
});

const pinForKind = (kind) => (kind === 'house' ? housePin : hotelPin);

const toCoord = (room) => {
    const lat = Number(room.latitude);
    const lng = Number(room.longitude);
    if (!Number.isFinite(lat) || !Number.isFinite(lng)) {
        return null;
    }
    return [lat, lng];
};

function spreadStackedPins(items) {
    const groups = new Map();
    items.forEach((item) => {
        const key = `${item.position[0].toFixed(5)},${item.position[1].toFixed(5)}`;
        const group = groups.get(key) || [];
        group.push(item);
        groups.set(key, group);
    });
    const spread = [];
    groups.forEach((group) => {
        group.forEach((item, index) => {
            if (group.length === 1) {
                spread.push(item);
                return;
            }
            const angle = (2 * Math.PI * index) / group.length;
            const radius = 0.012;
            spread.push({
                ...item,
                position: [
                    item.position[0] + radius * Math.cos(angle),
                    item.position[1] + (radius * Math.sin(angle)) / Math.cos(item.position[0] * Math.PI / 180)
                ]
            });
        });
    });
    return spread;
}

function FitListings({ points }) {
    const map = useMap();

    useEffect(() => {
        if (!points.length) {
            map.setView(MAP_REGIONS.armenia.center, MAP_REGIONS.armenia.zoom, { animate: false });
            return;
        }
        if (points.length === 1) {
            map.setView(points[0], 12, { animate: false });
            return;
        }
        map.fitBounds(points, { padding: [48, 48], maxZoom: 11, animate: false });
    }, [map, points]);

    return null;
}

const ArmeniaMapPage = () => {
    const { t, locale } = useUiLocale();
    const { formatMoneyPerNight, priceCaption } = useMoney();
    const [searchParams, setSearchParams] = useSearchParams();
    const propertyKind = String(searchParams.get('propertyKind') || '').toUpperCase();
    const kindFilter = propertyKind === PROPERTY_KIND.HOTEL || propertyKind === PROPERTY_KIND.HOUSE
        ? propertyKind
        : '';
    const [rooms, setRooms] = useState([]);
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState(null);
    const [reloadToken, setReloadToken] = useState(0);

    const loadListings = useCallback(async () => {
        const response = await ApiService.searchRooms(mapSearchQuery(kindFilter));
        if (response.statusCode === 200) {
            return { rooms: response.roomList || [], error: null };
        }
        return { rooms: [], error: t(COPY.map.error) };
    }, [kindFilter, t]);

    useEffect(() => {
        let cancelled = false;
        const load = async () => {
            try {
                setLoading(true);
                setError(null);
                const result = await loadListings();
                if (cancelled) {
                    return;
                }
                setRooms(result.rooms);
                setError(result.error);
            } catch (err) {
                if (!cancelled) {
                    setError(err.message || t(COPY.map.error));
                    setRooms([]);
                }
            } finally {
                if (!cancelled) {
                    setLoading(false);
                }
            }
        };
        load();
        return () => {
            cancelled = true;
        };
    }, [loadListings, reloadToken, t]);

    const mappedRooms = useMemo(
        () => spreadStackedPins(rooms
            .map((room) => ({ room, position: toCoord(room), kind: mapPinKind(room) }))
            .filter((item) => item.position)),
        [rooms]
    );
    // One map with every pin. It opens on Armenia, or both countries would shrink to dots; Egypt is a drag away.
    const points = useMemo(
        () => mappedRooms.map((item) => item.position).filter((position) => inRegion(MAP_REGIONS.armenia, position)),
        [mappedRooms]
    );

    return (
        <div className="armenia-map-page">
            <h1 className="armenia-map-title">
                {t(COPY.map.title)}
            </h1>
            <p className="armenia-map-lead">
                {t(COPY.map.lead)}{' '}
                {t(COPY.common.pricesAre, priceCaption)}
            </p>

            <div className="armenia-map-toolbar">
                <div className="armenia-map-filter">
                    <span>{t(COPY.map.type)}</span>
                    <KindChips
                        value={kindFilter}
                        onChange={(nextKind) => {
                            if (nextKind) {
                                setSearchParams({ propertyKind: nextKind }, { replace: true });
                            } else {
                                setSearchParams({}, { replace: true });
                            }
                        }}
                        options={MAP_KIND_CHIP_OPTIONS}
                        ariaLabel="Housing Type"
                    />
                </div>
                <div className="armenia-map-legend" aria-label="Map legend">
                    <span>
                        <span className="armenia-map-pin-mark hotel" aria-hidden="true"><i className="fas fa-hotel" /></span>
                        {t(COPY.map.hotelPin)}
                    </span>
                    <span>
                        <span className="armenia-map-pin-mark house" aria-hidden="true"><i className="fas fa-house" /></span>
                        {t(COPY.map.housePin)}
                    </span>
                </div>
                <Link className="armenia-map-catalog-link" to={catalogHref(kindFilter)}>
                    {t(COPY.map.catalog)}
                </Link>
            </div>

            {error && (
                <StatusNotice
                    kind="error"
                    title={error}
                    actionLabel={t(COPY.search.retry)}
                    onAction={() => setReloadToken((token) => token + 1)}
                />
            )}
            {loading && !error && (
                <StatusNotice kind="loading" title={t(COPY.map.loading)} />
            )}
            {!loading && !error && mappedRooms.length === 0 && (
                <StatusNotice kind="empty" title={t(COPY.map.empty)} />
            )}

            <div className="armenia-map-canvas">
                <MapContainer
                    center={MAP_REGIONS.armenia.center}
                    zoom={MAP_REGIONS.armenia.zoom}
                    minZoom={5}
                    maxBounds={MAP_BOUNDS}
                    maxBoundsViscosity={1}
                    scrollWheelZoom
                    style={{ height: '100%', width: '100%' }}
                >
                    <TileLayer
                        url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
                        attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>'
                    />
                    <FitListings points={points} />
                    {mappedRooms.map(({ room, position, kind }) => (
                        <Marker key={room.id} position={position} icon={pinForKind(kind)}>
                            <Popup>
                                <div className="armenia-map-popup">
                                    <strong>{listingStayTitle(room, locale)}</strong>
                                    <span>{listingProductLabel(room, locale)}{room.city ? ` · ${labelCity(room.city, locale)}` : ''}{room.address ? ` · ${room.address}` : ''}</span>
                                    <span>{formatMoneyPerNight(room.roomPrice)}</span>
                                    <Link to={`/room-details-book/${room.id}`}>{t(COPY.map.view)}</Link>
                                </div>
                            </Popup>
                        </Marker>
                    ))}
                </MapContainer>
            </div>
        </div>
    );
};

export default ArmeniaMapPage;
