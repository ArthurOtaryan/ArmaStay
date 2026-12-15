import React, { useEffect, useMemo } from 'react';
import { MapContainer, Marker, Polyline, Popup, TileLayer, useMap } from 'react-leaflet';
import L from 'leaflet';
import '../map/leafletFix';
import 'leaflet/dist/leaflet.css';

const ARMENIA_CENTER = [40.2, 44.9];

const homePin = () => L.divIcon({
    className: 'route-pin route-pin--home',
    html: '<span class="route-pin-mark route-pin-mark--home" aria-hidden="true"><i class="fas fa-house"></i></span>',
    iconSize: [30, 30],
    iconAnchor: [15, 15],
    popupAnchor: [0, -16],
});

const numberedPin = (n) => L.divIcon({
    className: 'route-pin',
    html: `<span class="route-pin-mark" aria-hidden="true">${n}</span>`,
    iconSize: [32, 32],
    iconAnchor: [16, 16],
    popupAnchor: [0, -18],
});

/** Fits the map to the stops of the chosen variant whenever it changes. */
const FitStops = ({ points }) => {
    const map = useMap();
    useEffect(() => {
        if (points.length === 1) {
            map.setView(points[0], 11);
        } else if (points.length > 1) {
            map.fitBounds(L.latLngBounds(points), { padding: [48, 48] });
        }
    }, [map, points]);
    return null;
};

/**
 * The chosen route on a map: numbered stops in travel order and a line between them. `path` (optional) is a road
 * geometry [[lat, lng], …]; without it the line is straight from stop to stop.
 */
const RouteMap = ({ legs, path, renderPopup, endpoints = [] }) => {
    const stops = useMemo(() => legs.map((leg) => [leg.latitude, leg.longitude]), [legs]);
    // A suggested trip starts and ends in a town (usually Yerevan): the line goes there and back — a loop.
    const start = endpoints[0];
    const finish = endpoints[1];
    const points = useMemo(() => [...(start ? [start.point] : []), ...stops, ...(finish ? [finish.point] : [])],
        [start, finish, stops]);
    const line = path && path.length > 1 ? path : points;
    return (
        <div className="route-map">
            <MapContainer center={ARMENIA_CENTER} zoom={8} minZoom={6} scrollWheelZoom={false}
                style={{ height: '100%', width: '100%' }}>
                <TileLayer
                    url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
                    attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>'
                />
                <FitStops points={points} />
                {line.length > 1 && (
                    <Polyline positions={line} pathOptions={{ color: '#d9773a', weight: 4, opacity: 0.85, dashArray: path ? null : '8 8' }} />
                )}
                {endpoints.filter(Boolean).filter((end, index, all) => all.findIndex((other) => other.label === end.label) === index)
                    .map((end) => (
                        <Marker key={`end-${end.label}`} position={end.point} icon={homePin()}>
                            <Popup>{end.label}</Popup>
                        </Marker>
                    ))}
                {legs.map((leg) => (
                    <Marker key={`${leg.seq}-${leg.roomId}`} position={[leg.latitude, leg.longitude]} icon={numberedPin(leg.seq)}>
                        {renderPopup && <Popup>{renderPopup(leg)}</Popup>}
                    </Marker>
                ))}
            </MapContainer>
        </div>
    );
};

export default RouteMap;
