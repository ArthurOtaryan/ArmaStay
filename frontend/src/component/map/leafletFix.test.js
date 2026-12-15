import L from 'leaflet';
import './leafletFix';

test('a map removed during a zoom animation does not crash when the animation timer fires', () => {
    const map = L.map(document.createElement('div')).setView([40.18, 44.51], 8);
    // What _animateZoom() leaves for its 250 ms timer (jsdom has no CSS transitions).
    Object.assign(map, { _animatingZoom: true, _animateToCenter: L.latLng(40.5, 44.9), _animateToZoom: 10 });
    map.remove();
    expect(() => map._onZoomTransitionEnd()).not.toThrow();
});
