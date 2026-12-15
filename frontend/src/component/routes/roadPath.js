/**
 * Road geometry between the stops from OSRM (OpenStreetMap routing). Optional: switched off with
 * REACT_APP_OSRM_URL="" and, if the service is slow or down, the map simply draws straight lines — never an error.
 */
const DEFAULT_OSRM = 'https://router.project-osrm.org';
const TIMEOUT_MS = 4000;

export function osrmBase() {
    const configured = process.env.REACT_APP_OSRM_URL;
    if (configured === undefined) {
        return DEFAULT_OSRM;
    }
    return configured.trim().replace(/\/+$/, '');
}

/** points: [[lat, lng], …] → { path: [[lat, lng], …], legs: [{ km, minutes }] } or null. */
export async function fetchRoadPath(points, { base = osrmBase(), fetchImpl = (typeof window !== 'undefined' ? window.fetch?.bind(window) : undefined), timeoutMs = TIMEOUT_MS } = {}) {
    if (!base || !fetchImpl || !points || points.length < 2
        || points.some((p) => !Number.isFinite(p[0]) || !Number.isFinite(p[1]))) {
        return null;
    }
    const coords = points.map(([lat, lng]) => `${lng.toFixed(5)},${lat.toFixed(5)}`).join(';');
    const url = `${base}/route/v1/driving/${coords}?overview=full&geometries=geojson`;
    const controller = typeof AbortController === 'function' ? new AbortController() : null;
    const timer = controller ? setTimeout(() => controller.abort(), timeoutMs) : null;
    try {
        const response = await fetchImpl(url, controller ? { signal: controller.signal } : undefined);
        if (!response.ok) {
            return null;
        }
        const body = await response.json();
        const route = body?.code === 'Ok' ? body.routes?.[0] : null;
        const coordinates = route?.geometry?.coordinates;
        if (!Array.isArray(coordinates) || coordinates.length < 2) {
            return null;
        }
        return {
            path: coordinates.map(([lng, lat]) => [lat, lng]),
            legs: (route.legs || []).map((leg) => ({
                km: Math.round((leg.distance || 0) / 1000),
                minutes: Math.round((leg.duration || 0) / 60),
            })),
        };
    } catch (ignored) {
        return null; // offline, blocked or timed out: straight lines
    } finally {
        if (timer) {
            clearTimeout(timer);
        }
    }
}
