import React, { useEffect } from 'react';
import { MapContainer, TileLayer, Marker, Popup, useMapEvents } from 'react-leaflet';
import 'leaflet/dist/leaflet.css';
import '../styles/Map.css';
import L from 'leaflet';
import './map/leafletFix';

// Исправление проблемы с иконками маркеров
delete L.Icon.Default.prototype._getIconUrl;
L.Icon.Default.mergeOptions({
    iconRetinaUrl: require('leaflet/dist/images/marker-icon-2x.png'),
    iconUrl: require('leaflet/dist/images/marker-icon.png'),
    shadowUrl: require('leaflet/dist/images/marker-shadow.png'),
});

// Компонент для обработки кликов по карте
function MapClickHandler({ onClick }) {
    useMapEvents({
        click: (e) => {
            if (onClick) {
                onClick([e.latlng.lat, e.latlng.lng]);
            }
        },
    });
    return null;
}

// Компонент для обновления центра карты
function ChangeMapView({ position, map }) {
    useEffect(() => {
        if (map && position && position[0] && position[1]) {
            map.setView(position, map.getZoom());
        }
    }, [position, map]);
    
    return null;
}

const Map = ({ position = [40.1777, 44.5127], zoom = 13, onClick, title = "Местоположение" }) => {
    const [map, setMap] = React.useState(null);

    return (
        <div className="map-container">
            <div style={{ height: '400px', width: '100%' }}>
                <MapContainer
                    center={position}
                    zoom={zoom}
                    style={{ height: '100%', width: '100%' }}
                    whenCreated={setMap}
                >
                    <TileLayer
                        url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
                        attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
                    />
                    <Marker position={position}>
                        <Popup>
                            {title}
                        </Popup>
                    </Marker>
                    <MapClickHandler onClick={onClick} />
                    <ChangeMapView position={position} map={map} />
                </MapContainer>
            </div>
        </div>
    );
};

export default Map; 