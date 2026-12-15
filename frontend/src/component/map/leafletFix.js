import L from 'leaflet';

/**
 * Leaflet 1.9 finishes a zoom animation from a 250 ms timer that remove() does not cancel. Leaving the page during the
 * animation then crashed with "Cannot read properties of undefined (reading '_leaflet_pos')". Every file that renders a
 * map imports this module: a removed map no longer has an animation to finish.
 */
L.Map.addInitHook(function stopZoomAnimationOnRemove() {
    this.on('unload', () => {
        this._animatingZoom = false;
    });
});
