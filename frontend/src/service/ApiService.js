import { clearFavoriteIntent } from './favoriteIntent';
import axios from "axios"

// The session is an httpOnly cookie set by /auth/login: scripts never hold the JWT.
// The browser must send that cookie to the API, and every call names the app (CSRF guard on the server).
export const APP_HEADER = { 'X-Requested-With': 'ArmaStay' };
if (axios && axios.defaults) {
    axios.defaults.withCredentials = true;
    if (axios.defaults.headers && axios.defaults.headers.common) {
        Object.assign(axios.defaults.headers.common, APP_HEADER);
    }
}

export default class ApiService {

    static resolveBaseUrl(envUrl) {
        const url = String(envUrl || 'http://localhost:4040').trim().replace(/\/$/, '');
        return url || 'http://localhost:4040';
    }

    static BASE_URL = ApiService.resolveBaseUrl(process.env.REACT_APP_API_URL);

    static getHeader() {
        return {
            ...this.getAuthHeader(),
            "Content-Type": "application/json"
        };
    }

    static getAuthHeader() {
        return { ...APP_HEADER };
    }

    /** Keeps only what the UI needs (role, when the session ends); the token itself stays in the cookie. */
    static rememberSession(loginResponse) {
        if (!loginResponse || !loginResponse.role) return;
        localStorage.removeItem('token');
        localStorage.setItem('role', loginResponse.role);
        const exp = this.tokenExpiryMs(loginResponse.token);
        if (exp) {
            localStorage.setItem('sessionExpiresAt', String(exp));
        } else {
            localStorage.removeItem('sessionExpiresAt');
        }
    }

    static apiErrorMessage(error, fallback = 'Request failed') {
        const status = error.response?.status;
        const message = error.response?.data?.message;
        if (status === 401) {
            return 'Your session has ended. Please sign in again.';
        }
        if (status === 403) {
            return message || 'This action requires a Host account.';
        }
        return message || error.message || fallback;
    }

    static handleError(error) {
        const wrapped = new Error(this.apiErrorMessage(error));
        wrapped.response = error.response;
        wrapped.status = error.response?.status;
        return wrapped;
    }

    /**AUTH */

    /* This  register a new user */
    static async registerUser(registration) {
        const response = await axios.post(`${this.BASE_URL}/auth/register`, registration)
        return response.data
    }

    /* This  login a registered user */
    static async loginUser(loginDetails) {
        const response = await axios.post(`${this.BASE_URL}/auth/login`, loginDetails, {
            headers: this.getHeader()
        })
        if (response.data.statusCode === 200) {
            this.rememberSession(response.data);
        }
        return response.data
    }

    /***USERS */


    /*  This is  to get the user profile */
    static async getAllUsers() {
        const response = await axios.get(`${this.BASE_URL}/users/all?size=200`, {
            headers: this.getHeader()
        })
        return response.data
    }

    static async getUserProfile() {
        const response = await axios.get(`${this.BASE_URL}/users/get-logged-in-profile-info`, {
            headers: this.getHeader()
        })
        return response.data
    }


    /* This is the  to get a single user */
    static async getUser(userId) {
        const response = await axios.get(`${this.BASE_URL}/users/get-by-id/${userId}`, {
            headers: this.getHeader()
        })
        return response.data
    }

    /* This is the  to get user bookings by the user id */
    static async getUserBookings(userId) {
        const response = await axios.get(`${this.BASE_URL}/users/get-user-bookings/${userId}`, {
            headers: this.getHeader()
        })
        return response.data
    }


    /* This is to delete a user */
    static async deleteUser(userId) {
        const response = await axios.delete(`${this.BASE_URL}/users/delete/${userId}`, {
            headers: this.getHeader()
        })
        return response.data
    }

    static async deleteMyProfile() {
        const response = await axios.delete(`${this.BASE_URL}/users/delete-my-profile`, {
            headers: this.getHeader()
        })
        return response.data
    }

    static async uploadProfilePhoto(file) {
        const formData = new FormData();
        formData.append('photo', file);
        const response = await axios.post(`${this.BASE_URL}/users/upload-profile-photo`, formData, {
            headers: this.getAuthHeader()
        });
        return response.data;
    }

    /**ROOM */
    /* This  adds a new room room to the database */
    static async addRoom(formData) {
        const result = await axios.post(`${this.BASE_URL}/rooms/add`, formData, {
            headers: {
                ...this.getHeader(),
                'Content-Type': 'multipart/form-data'
            }
        });
        return result.data;
    }

    static async getAdminHotels() {
        const response = await axios.get(`${this.BASE_URL}/admin/hotels`, {
            headers: this.getHeader()
        });
        return response.data;
    }

    static async createHotel(hotel) {
        const response = await axios.post(`${this.BASE_URL}/admin/hotels`, hotel, {
            headers: this.getHeader()
        });
        return response.data;
    }

    static async getAdminEvents(status = '') {
        const query = status ? `?status=${encodeURIComponent(status)}` : '';
        const response = await axios.get(`${this.BASE_URL}/admin/events${query}`, {
            headers: this.getHeader()
        });
        return response.data;
    }

    static async createEvent(event) {
        const response = await axios.post(`${this.BASE_URL}/admin/events`, event, {
            headers: this.getHeader()
        });
        return response.data;
    }

    static async setEventStatus(eventId, action) {
        const response = await axios.post(`${this.BASE_URL}/admin/events/${eventId}/${action}`, {}, {
            headers: this.getHeader()
        });
        return response.data;
    }

    /** { text } or { url } -> unsaved previews in eventList */
    static async extractEvents(source) {
        const response = await axios.post(`${this.BASE_URL}/admin/events/extract`, source, {
            headers: this.getHeader()
        });
        return response.data;
    }

    static async saveExtractedEvents(events) {
        const response = await axios.post(`${this.BASE_URL}/admin/events/batch`, events, {
            headers: this.getHeader()
        });
        return response.data;
    }

    static async runPriceSuggestions() {
        const response = await axios.post(`${this.BASE_URL}/admin/pricing/run`, {}, {
            headers: this.getHeader()
        });
        return response.data;
    }

    static async runEventCollector() {
        const response = await axios.post(`${this.BASE_URL}/admin/events/collect`, {}, {
            headers: this.getHeader()
        });
        return response.data;
    }

    /* This  gets all availavle rooms */
    static async getAllAvailableRooms(checkInDate, checkOutDate) {
        const result = await axios.get(
            `${this.BASE_URL}/rooms/all-available-rooms?checkInDate=${checkInDate}&checkOutDate=${checkOutDate}`
        )
        return result.data
    }


    /* This  gets all availavle by dates rooms from the database with a given date and a room type */
    static async getAvailableRoomsByDateAndType(checkInDate, checkOutDate, roomType) {
        const result = await axios.get(
            `${this.BASE_URL}/rooms/available-rooms-by-date-and-type?checkInDate=${checkInDate}
		&checkOutDate=${checkOutDate}&roomType=${roomType}`
        )
        return result.data
    }

    /* This  gets all room types from thee database */
    static async getRoomTypes() {
        const response = await axios.get(`${this.BASE_URL}/rooms/types`)
        return Array.isArray(response.data) ? response.data : []
    }

    /** The amenity catalog (AMN): {categories, amenities} with en/ru/hy labels. */
    static async getAmenityCatalog() {
        const result = await axios.get(`${this.BASE_URL}/rooms/amenities`)
        return result.data?.data || { categories: [], amenities: [] }
    }

    /** Body {amenities: "WIFI:100,PARKING:FREE"}; a change sends the listing back to moderation. */
    static async setLandlordAmenities(roomId, amenities) {
        const response = await axios.put(`${this.BASE_URL}/landlord/rooms/${roomId}/amenities`, { amenities }, {
            headers: this.getHeader()
        });
        return response.data;
    }

    static async getCities() {
        const response = await axios.get(`${this.BASE_URL}/rooms/cities`)
        return Array.isArray(response.data) ? response.data : []
    }

    static async getGeoCatalog() {
        const result = await axios.get(`${this.BASE_URL}/rooms/geo-catalog`)
        const payload = result.data
        if (Array.isArray(payload)) {
            return payload
        }
        return Array.isArray(payload?.data) ? payload.data : []
    }

    static async searchRooms(filters = {}) {
        const params = new URLSearchParams()
        Object.entries(filters).forEach(([key, value]) => {
            if (value === undefined || value === null || value === '') {
                return
            }
            params.append(key, String(value))
        })
        const query = params.toString()
        // The token (if any) adds isFavorite to the cards; the search itself is public.
        const result = await axios.get(`${this.BASE_URL}/rooms/search${query ? `?${query}` : ''}`, {
            headers: this.getAuthHeader()
        })
        return result.data
    }

    /** The signed-in user's own favorites, newest first. */
    static async getFavorites(lang) {
        const result = await axios.get(`${this.BASE_URL}/favorites`, { headers: this.getAuthHeader(), params: { lang } });
        return result.data;
    }

    static async addFavorite(roomId) {
        const result = await axios.post(`${this.BASE_URL}/favorites/${roomId}`, {}, { headers: this.getHeader() });
        return result.data;
    }

    static async removeFavorite(roomId) {
        const result = await axios.delete(`${this.BASE_URL}/favorites/${roomId}`, { headers: this.getAuthHeader() });
        return result.data;
    }

    /** A card whose listing was deleted has no room id. */
    static async removeFavoriteEntry(favoriteId) {
        const result = await axios.delete(`${this.BASE_URL}/favorites/entries/${favoriteId}`, { headers: this.getAuthHeader() });
        return result.data;
    }

    static async saveFavoriteNote(roomId, note) {
        const result = await axios.put(`${this.BASE_URL}/favorites/${roomId}/note`, { note }, { headers: this.getHeader() });
        return result.data;
    }

    /* This  gets all rooms from the database */
    static async getAllRooms() {
        const result = await axios.get(`${this.BASE_URL}/rooms/all?size=200`, { headers: this.getAuthHeader() })
        return result.data
    }

    /* This funcction gets a room by the id */
    /** Public: price of each night (base or the event price the host accepted). */
    static async getNightlyPrices(roomId, checkIn, checkOut) {
        const result = await axios.get(`${this.BASE_URL}/rooms/${roomId}/nightly-prices`, {
            params: { checkIn, checkOut }
        });
        return result.data;
    }

    /** Public: AI summary of the reviews in the given language; data is null when there is none. */
    static async getReviewSummary(roomId, lang) {
        const result = await axios.get(`${this.BASE_URL}/rooms/${roomId}/review-summary`, {
            params: { lang }
        });
        return result.data;
    }

    /** Public: published part of the honesty check (promises vs reviews); null when there is nothing to show (204). */
    static async getHonesty(roomId, lang) {
        const result = await axios.get(`${this.BASE_URL}/rooms/${roomId}/honesty`, {
            params: { lang }
        });
        return result.status === 204 ? null : result.data;
    }

    /** Landlord: own full honesty report, drafts included. */
    static async getLandlordHonesty(roomId, lang) {
        const response = await axios.get(`${this.BASE_URL}/landlord/rooms/${roomId}/honesty`, {
            headers: this.getAuthHeader(),
            params: { lang }
        });
        return response.data;
    }

    /** Landlord: public reply to one flag (≤ 300 characters, no links). */
    static async replyToHonestyFlag(roomId, aspect, text) {
        const response = await axios.post(`${this.BASE_URL}/landlord/rooms/${roomId}/honesty/${aspect}/reply`, { text }, {
            headers: this.getHeader()
        });
        return response.data;
    }

    /** Landlord: wave notice, reviews behind the flags and the state of disputes. */
    static async getReviewDisputes(roomId, lang) {
        const response = await axios.get(`${this.BASE_URL}/landlord/rooms/${roomId}/review-disputes`, {
            headers: this.getAuthHeader(),
            params: { lang }
        });
        return response.data;
    }

    static async disputeReview(roomId, reviewId, text) {
        const response = await axios.post(`${this.BASE_URL}/landlord/rooms/${roomId}/review-disputes/${reviewId}`, { text }, {
            headers: this.getHeader()
        });
        return response.data;
    }

    /** Admin: open waves and disputes with a summary of the signals. */
    static async getReviewTrustQueue(lang) {
        const response = await axios.get(`${this.BASE_URL}/admin/review-trust`, {
            headers: this.getAuthHeader(),
            params: { lang }
        });
        return response.data;
    }

    static async getReviewTrustRoom(roomId) {
        const response = await axios.get(`${this.BASE_URL}/admin/review-trust/rooms/${roomId}`, {
            headers: this.getAuthHeader()
        });
        return response.data;
    }

    static async decideReviewTrust(reviewId, counts, reason) {
        const response = await axios.post(`${this.BASE_URL}/admin/review-trust/reviews/${reviewId}/decision`, { counts, reason }, {
            headers: this.getHeader()
        });
        return response.data;
    }

    static async closeReviewBurst(roomId, note) {
        const response = await axios.post(`${this.BASE_URL}/admin/review-trust/rooms/${roomId}/burst/close`, { note }, {
            headers: this.getHeader()
        });
        return response.data;
    }

    /** Dev only: fails (404 or 403) when the server has no demo reset. */
    static async getDemoResetAvailable() {
        const response = await axios.get(`${this.BASE_URL}/admin/demo`, { headers: this.getAuthHeader() });
        return Boolean(response.data?.data?.resetAvailable);
    }

    /** Changes nothing: the database name and how many rows the reset would remove. */
    static async getDemoResetPreview() {
        const response = await axios.get(`${this.BASE_URL}/admin/demo/preview`, { headers: this.getAuthHeader() });
        return response.data;
    }

    /** @param {string} database the name the admin typed; the server refuses any other than its own */
    static async resetDemo(database) {
        const response = await axios.post(`${this.BASE_URL}/admin/demo/reset`, { database }, { headers: this.getAuthHeader() });
        return response.data;
    }

    static async getAdminHonesty(status, lang) {
        const response = await axios.get(`${this.BASE_URL}/admin/honesty`, {
            headers: this.getAuthHeader(),
            params: { status: status || undefined, lang }
        });
        return response.data;
    }

    static async dismissHonestyFlag(roomId, aspect, reason) {
        const response = await axios.post(`${this.BASE_URL}/admin/honesty/${roomId}/${aspect}/dismiss`, { reason }, {
            headers: this.getHeader()
        });
        return response.data;
    }

    /** Admin moderation: hide the host's public reply to a flag. */
    static async removeHonestyReply(roomId, aspect) {
        const response = await axios.delete(`${this.BASE_URL}/admin/honesty/${roomId}/${aspect}/reply`, {
            headers: this.getAuthHeader()
        });
        return response.data;
    }

    /** Admin: run the whole check on pasted text; nothing is saved. */
    static async previewHonesty(description, reviews, lang) {
        const response = await axios.post(`${this.BASE_URL}/admin/honesty/preview`, { description, reviews, lang }, {
            headers: this.getHeader()
        });
        return response.data;
    }

    static async startHonestyBackfill(delayMs) {
        const response = await axios.post(`${this.BASE_URL}/admin/honesty/backfill`, {}, {
            headers: this.getAuthHeader(),
            params: { delayMs }
        });
        return response.data;
    }

    static async getHonestyBackfill() {
        const response = await axios.get(`${this.BASE_URL}/admin/honesty/backfill`, {
            headers: this.getAuthHeader()
        });
        return response.data;
    }

    /** Public: is the price for these dates the usual one, why, and how to pay less; null when the check is off (204). */
    static async getPriceFairness(roomId, checkIn, checkOut, adults, lang) {
        const result = await axios.get(`${this.BASE_URL}/rooms/${roomId}/price-fairness`, {
            params: { checkIn, checkOut, adults, lang }
        });
        return result.status === 204 ? null : result.data;
    }

    /** Public: events this stay can be linked to (venue nearby, dates match) and whether the listing has event protection. */
    static async getLinkableEvents(roomId, checkIn, checkOut) {
        const result = await axios.get(`${this.BASE_URL}/rooms/${roomId}/linkable-events`, { params: { checkIn, checkOut } });
        return result.data;
    }

    /** Public: traffic-light colours for up to 30 search cards with the same dates, in one request. */
    static async getPriceFairnessBatch(checkIn, checkOut, adults, roomIds) {
        const result = await axios.post(`${this.BASE_URL}/rooms/price-fairness/batch`, { checkIn, checkOut, adults, roomIds });
        return result.status === 204 ? null : result.data;
    }

    /** Public: raised demand on these nights from approved events nearby, and calmer dates. */
    static async getRoomDemand(roomId, checkIn, checkOut) {
        const result = await axios.get(`${this.BASE_URL}/rooms/${roomId}/demand`, {
            params: { checkIn, checkOut }
        });
        return result.data;
    }

    static async getRoomById(roomId) {
        const result = await axios.get(`${this.BASE_URL}/rooms/room-by-id/${roomId}`, {
            headers: this.getHeader()
        });
        return result.data;
    }

    /* This  deletes a room by the Id */
    static async deleteRoom(roomId) {
        const result = await axios.delete(`${this.BASE_URL}/rooms/delete/${roomId}`, {
            headers: this.getHeader()
        })
        return result.data
    }

    /* This updates a room */
    static async updateRoom(roomId, formData) {
        const result = await axios.put(`${this.BASE_URL}/rooms/update/${roomId}`, formData, {
            headers: {
                ...this.getHeader(),
                'Content-Type': 'multipart/form-data'
            }
        });
        return result.data;
    }


    /**BOOKING */
    /* This  saves a new booking to the databse */
    static async bookRoom(roomId, userId, booking) {
        const response = await axios.post(`${this.BASE_URL}/bookings/book-room/${roomId}/${userId}`, booking, {
            headers: this.getHeader()
        })
        return response.data
    }

    /* This  gets alll bokings from the database */
    static async getAllBookings() {
        const result = await axios.get(`${this.BASE_URL}/bookings/all?size=200`, {
            headers: this.getHeader()
        })
        return result.data
    }

    /* This  get booking by the cnfirmation code */
    static async getBookingByConfirmationCode(bookingCode) {
        const result = await axios.get(
            `${this.BASE_URL}/bookings/get-by-confirmation-code/${bookingCode}`,
            {
                headers: this.getHeader(),
                withCredentials: true
            }
        );
        return result.data;
    }

    /* This is the  to cancel user booking */
    static async cancelBooking(bookingId) {
        const result = await axios.delete(`${this.BASE_URL}/bookings/cancel/${bookingId}`, {
            headers: this.getHeader()
        })
        return result.data
    }

    static async abandonCheckout(bookingId) {
        const response = await axios.post(`${this.BASE_URL}/bookings/abandon/${bookingId}`, {}, {
            headers: this.getHeader()
        });
        return response.data;
    }


    /**AUTHENTICATION CHECKER */
    static logout() {
        const hadSession = !!localStorage.getItem('role');
        this.clearSession();
        clearFavoriteIntent();
        if (!hadSession) {
            return;
        }
        // The server ends every session of the account and drops the cookie.
        axios.post(`${this.BASE_URL}/auth/logout`, {}, {
            headers: this.getHeader()
        }).catch(() => {});
    }

    /** Reads `exp` from the JWT payload. An unreadable token is left to the server to judge. */
    static isTokenExpired(token, now = Date.now()) {
        const exp = this.tokenExpiryMs(token);
        return exp !== null && exp <= now;
    }

    /** `exp` of a JWT in ms, or null when it cannot be read. */
    static tokenExpiryMs(token) {
        try {
            const payload = String(token || '').split('.')[1];
            if (!payload) return null;
            const json = JSON.parse(atob(payload.replace(/-/g, '+').replace(/_/g, '/')));
            return typeof json.exp === 'number' ? json.exp * 1000 : null;
        } catch (e) {
            return null;
        }
    }

    static clearSession() {
        localStorage.removeItem('token');
        localStorage.removeItem('role');
        localStorage.removeItem('sessionExpiresAt');
    }

    /**
     * A 401 on a request that carried our token means the session is over (expired,
     * logged out elsewhere, password reset). Drop it and send the user to sign in.
     * Called once from index.js.
     */
    static installSessionGuard() {
        axios.interceptors.response.use(
            (response) => response,
            (error) => {
                const url = String(error.config?.url || '');
                const hadSession = !!localStorage.getItem('role') && !url.includes('/auth/');
                if (error.response?.status === 401 && hadSession) {
                    this.clearSession();
                    if (!window.location.pathname.startsWith('/login')) {
                        window.location.assign('/login');
                    }
                }
                return Promise.reject(error);
            }
        );
    }

    static isAuthenticated() {
        if (localStorage.getItem('token')) {
            // A session from before the cookie: the server no longer accepts it from here, sign in again.
            this.clearSession();
            return false;
        }
        if (!localStorage.getItem('role')) return false;
        const exp = Number(localStorage.getItem('sessionExpiresAt'));
        if (exp && exp <= Date.now()) {
            this.clearSession();
            return false;
        }
        return true;
    }

    static isAdmin() {
        return localStorage.getItem('role') === 'ADMIN';
    }

    static isUser() {
        return localStorage.getItem('role') === 'USER';
    }

    static isLandlord() {
        return localStorage.getItem('role') === 'LANDLORD';
    }

    static homePathForRole(role = localStorage.getItem('role')) {
        if (role === 'ADMIN') return '/admin';
        if (role === 'LANDLORD') return '/landlord';
        return '/home';
    }

    /** LANDLORD REVIEWS: reviews of own listings and public replies */
    static async getLandlordReviews() {
        const response = await axios.get(`${this.BASE_URL}/landlord/reviews`, { headers: this.getHeader() });
        return response.data;
    }

    static async replyToReview(reviewId, text) {
        const response = await axios.put(`${this.BASE_URL}/landlord/reviews/${reviewId}/reply`, { text }, { headers: this.getHeader() });
        return response.data;
    }

    static async removeReviewReply(reviewId) {
        const response = await axios.delete(`${this.BASE_URL}/landlord/reviews/${reviewId}/reply`, { headers: this.getHeader() });
        return response.data;
    }

    /** LANDLORD LISTINGS */
    static async getLandlordRooms() {
        const response = await axios.get(`${this.BASE_URL}/landlord/rooms`, {
            headers: this.getAuthHeader()
        });
        return response.data;
    }

    static async getLandlordRoom(roomId) {
        const response = await axios.get(`${this.BASE_URL}/landlord/rooms/${roomId}`, {
            headers: this.getAuthHeader()
        });
        return response.data;
    }

    /** Route planner (RTE-3): up to three variants for a route; public and read-only. */
    static async planRoute(request) {
        const response = await axios.post(`${this.BASE_URL}/routes/plan`, request, { headers: this.getHeader() });
        return response.data;
    }

    /** Route booking (RTE-4/5): hold every leg or none, one payment, cancel by each stay's policy. */
    static async bookRoute(request, roomIds, demoTakeMiddle = false) {
        const body = demoTakeMiddle ? { request, roomIds, demoTakeMiddle: true } : { request, roomIds };
        const response = await axios.post(`${this.BASE_URL}/routes/book`, body, { headers: this.getHeader() });
        return response.data;
    }

    /** Dev demo tools (RTE-7): { takeMiddle } — whether the rollback scene can be staged. */
    static async getRouteDemo() {
        const response = await axios.get(`${this.BASE_URL}/routes/demo`);
        return response.data;
    }

    static async payRoute(routeId) {
        const response = await axios.post(`${this.BASE_URL}/routes/${routeId}/pay`, {}, { headers: this.getHeader() });
        return response.data;
    }

    static async confirmRoute(routeId, paymentIntentId) {
        const response = await axios.post(`${this.BASE_URL}/routes/${routeId}/confirm`, { paymentIntentId }, { headers: this.getHeader() });
        return response.data;
    }

    static async getRoute(routeId) {
        const response = await axios.get(`${this.BASE_URL}/routes/${routeId}`, { headers: this.getHeader() });
        return response.data;
    }

    static async getMyRoutes() {
        const response = await axios.get(`${this.BASE_URL}/routes/mine`, { headers: this.getHeader() });
        return response.data;
    }

    static async routeCancelQuote(routeId, scope) {
        const response = await axios.post(`${this.BASE_URL}/routes/${routeId}/cancel-quote`, { scope }, { headers: this.getHeader() });
        return response.data;
    }

    /** `legs`: the legs shown in the quote, so a repeated click cannot cancel the next leg. */
    static async cancelRoute(routeId, scope, legs) {
        const response = await axios.post(`${this.BASE_URL}/routes/${routeId}/cancel`, { scope, legs }, { headers: this.getHeader() });
        return response.data;
    }

    /** Route parser (RTE-2): a described trip -> a draft for the form (needs sign-in). */
    static async parseRoute(text) {
        const response = await axios.post(`${this.BASE_URL}/routes/parse`, { text }, { headers: this.getHeader() });
        return response.data;
    }

    /** Trip suggestions (SUG): request fields -> up to three trips with places, nights, order and lodging price. */
    static async suggestTrip(request) {
        const response = await axios.post(`${this.BASE_URL}/trips/suggest`, request, { headers: this.getHeader() });
        return response.data;
    }

    /** Trip suggestions from one message ("11 days from 5 June, nature and monasteries"); needs sign-in. */
    static async suggestTripText(text) {
        const response = await axios.post(`${this.BASE_URL}/trips/suggest-text`, { text }, { headers: this.getHeader() });
        return response.data;
    }

    /** Guest: own event protection cases (EVP-6). */
    static async getMyProtectionCases() {
        const response = await axios.get(`${this.BASE_URL}/protection-cases/mine`, { headers: this.getAuthHeader() });
        return response.data;
    }

    /** Guest: answer an offer — REFUND, KEEP or MOVE. */
    static async chooseProtection(caseId, choice) {
        const response = await axios.post(`${this.BASE_URL}/protection-cases/${caseId}/choose`, { choice }, { headers: this.getHeader() });
        return response.data;
    }

    /** Landlord: event protection cases on own listings. */
    static async getHostProtectionCases() {
        const response = await axios.get(`${this.BASE_URL}/landlord/rooms/protection-cases`, { headers: this.getAuthHeader() });
        return response.data;
    }

    /** Admin: how many upcoming bookings an event cancel/reschedule would touch. */
    static async getEventProtectionImpact(eventId) {
        const response = await axios.get(`${this.BASE_URL}/admin/events/${eventId}/protection-impact`, { headers: this.getAuthHeader() });
        return response.data;
    }

    static async cancelEvent(eventId, reason) {
        const response = await axios.post(`${this.BASE_URL}/admin/events/${eventId}/cancel`, { reason }, { headers: this.getHeader() });
        return response.data;
    }

    static async rescheduleEvent(eventId, startsOn, endsOn, reason) {
        const response = await axios.post(`${this.BASE_URL}/admin/events/${eventId}/reschedule`, { startsOn, endsOn, reason }, { headers: this.getHeader() });
        return response.data;
    }

    /** Admin: approved events the collector no longer finds at their source (hints only). */
    static async getEventSourceHints() {
        const response = await axios.get(`${this.BASE_URL}/admin/events/source-hints`, { headers: this.getAuthHeader() });
        return response.data;
    }

    /** Landlord: event protection on/off for an own listing (no re-moderation; logged on the server). */
    static async setLandlordEventProtection(roomId, enabled) {
        const response = await axios.put(`${this.BASE_URL}/landlord/rooms/${roomId}/event-protection`, { enabled }, {
            headers: this.getHeader()
        });
        return response.data;
    }

    static async getPriceSuggestions(roomId, lang) {
        const response = await axios.get(`${this.BASE_URL}/landlord/rooms/${roomId}/price-suggestions`, {
            headers: this.getAuthHeader(),
            params: { lang }
        });
        return response.data;
    }

    /** action: accept | reject */
    static async decidePriceSuggestion(roomId, suggestionId, action) {
        const response = await axios.post(
            `${this.BASE_URL}/landlord/rooms/${roomId}/price-suggestions/${suggestionId}/${action}`, {},
            { headers: this.getAuthHeader() }
        );
        return response.data;
    }

    static async acceptAllPriceSuggestions(roomId) {
        const response = await axios.post(`${this.BASE_URL}/landlord/rooms/${roomId}/price-suggestions/accept-all`, {}, {
            headers: this.getAuthHeader()
        });
        return response.data;
    }

    static async getLandlordRoomCalendar(roomId, year, month) {
        const query = year && month ? `?year=${year}&month=${month}` : '';
        const response = await axios.get(`${this.BASE_URL}/landlord/rooms/${roomId}/calendar${query}`, {
            headers: this.getAuthHeader()
        });
        return response.data;
    }

    static async closeLandlordDates(roomId, payload) {
        const response = await axios.post(`${this.BASE_URL}/landlord/rooms/${roomId}/blocks`, payload, {
            headers: this.getAuthHeader()
        });
        return response.data;
    }

    static async openLandlordDates(roomId, blockId) {
        const response = await axios.delete(`${this.BASE_URL}/landlord/rooms/${roomId}/blocks/${blockId}`, {
            headers: this.getAuthHeader()
        });
        return response.data;
    }

    static async getAdminRoomCalendar(roomId, year, month) {
        const query = year && month ? `?year=${year}&month=${month}` : '';
        const response = await axios.get(`${this.BASE_URL}/admin/rooms/${roomId}/calendar${query}`, {
            headers: this.getAuthHeader()
        });
        return response.data;
    }

    static async cancelIncomingBooking(bookingId) {
        const response = await axios.post(`${this.BASE_URL}/landlord/rooms/bookings/${bookingId}/cancel`, {}, {
            headers: this.getAuthHeader()
        });
        return response.data;
    }

    static async getLandlordIncomingBookings() {
        const response = await axios.get(`${this.BASE_URL}/landlord/rooms/bookings`, {
            headers: this.getAuthHeader()
        });
        return response.data;
    }

    static async createLandlordRoom(formData) {
        const response = await axios.post(`${this.BASE_URL}/landlord/rooms`, formData, {
            headers: this.getAuthHeader()
        });
        return response.data;
    }

    static async updateLandlordRoom(roomId, formData) {
        const response = await axios.put(`${this.BASE_URL}/landlord/rooms/${roomId}`, formData, {
            headers: this.getAuthHeader()
        });
        return response.data;
    }

    static async deleteLandlordRoom(roomId) {
        const response = await axios.delete(`${this.BASE_URL}/landlord/rooms/${roomId}`, {
            headers: this.getAuthHeader()
        });
        return response.data;
    }

    static async addLandlordImages(roomId, formData) {
        const response = await axios.post(`${this.BASE_URL}/landlord/rooms/${roomId}/images`, formData, {
            headers: this.getAuthHeader()
        });
        return response.data;
    }

    static async deleteLandlordImage(roomId, imageId) {
        const response = await axios.delete(`${this.BASE_URL}/landlord/rooms/${roomId}/images/${imageId}`, {
            headers: this.getAuthHeader()
        });
        return response.data;
    }

    static async setLandlordPrimaryImage(roomId, imageId) {
        const response = await axios.put(
            `${this.BASE_URL}/landlord/rooms/${roomId}/images/${imageId}/primary`,
            {},
            { headers: this.getHeader() }
        );
        return response.data;
    }

    static async reorderLandlordImages(roomId, images) {
        const response = await axios.put(
            `${this.BASE_URL}/landlord/rooms/${roomId}/images/reorder`,
            { images },
            { headers: this.getHeader() }
        );
        return response.data;
    }

    /** ADMIN MODERATION */
    static async getAdminRooms(status) {
        const query = status ? `?status=${encodeURIComponent(status)}` : '';
        const response = await axios.get(`${this.BASE_URL}/admin/rooms${query}`, {
            headers: this.getAuthHeader()
        });
        return response.data;
    }

    static async getAdminSummary() {
        const response = await axios.get(`${this.BASE_URL}/admin/summary`, {
            headers: this.getAuthHeader()
        });
        return response.data;
    }

    static async getAdminRoom(roomId) {
        const response = await axios.get(`${this.BASE_URL}/admin/rooms/${roomId}`, {
            headers: this.getAuthHeader()
        });
        return response.data;
    }

    static async approveAdminRoom(roomId) {
        const response = await axios.put(`${this.BASE_URL}/admin/rooms/${roomId}/approve`, {}, {
            headers: this.getHeader()
        });
        return response.data;
    }

    static async rejectAdminRoom(roomId, moderationNote) {
        const response = await axios.put(`${this.BASE_URL}/admin/rooms/${roomId}/reject`, { moderationNote }, {
            headers: this.getHeader()
        });
        return response.data;
    }

    static async deleteAdminModeratedRoom(roomId) {
        const response = await axios.delete(`${this.BASE_URL}/admin/rooms/${roomId}`, {
            headers: this.getAuthHeader()
        });
        return response.data;
    }

    static async addReview(userId, roomId, rating, comment) {
        const response = await axios.post(`${this.BASE_URL}/reviews/add`, null, {
            headers: this.getHeader(),
            params: { userId, roomId, rating, comment }
        });
        return response.data;
    }

    static async getRoomReviews(roomId) {
        const response = await axios.get(`${this.BASE_URL}/reviews/room/${roomId}`, {
            headers: this.getHeader()
        });
        return response.data;
    }

    static async getUserReviews(userId) {
        const response = await axios.get(`${this.BASE_URL}/reviews/user/${userId}`, {
            headers: this.getHeader()
        });
        return response.data;
    }

    static async deleteReview(reviewId) {
        const response = await axios.delete(`${this.BASE_URL}/reviews/${reviewId}`, {
            headers: this.getHeader()
        });
        return response.data;
    }

    static async updateReview(reviewId, rating, comment) {
        const response = await axios.put(`${this.BASE_URL}/reviews/${reviewId}`, null, {
            headers: this.getHeader(),
            params: { rating, comment }
        });
        return response.data;
    }

    /**PAYMENT */
    static async createPaymentIntent(stay) {
        const response = await axios.post(`${this.BASE_URL}/api/payment-intent`, {
            roomId: stay.roomId,
            checkInDate: stay.checkInDate,
            checkOutDate: stay.checkOutDate,
            numOfAdults: stay.numOfAdults,
            numOfChildren: stay.numOfChildren,
            linkedEventId: stay.linkedEventId || undefined
        }, {
            headers: this.getHeader()
        });
        return response.data;
    }

    static async confirmBooking(paymentIntentId) {
        const response = await axios.post(`${this.BASE_URL}/bookings/confirm`, { paymentIntentId }, {
            headers: this.getHeader()
        });
        return response.data;
    }

    // Password Reset Methods
    static async sendPasswordResetCode(email) {
        try {
            const response = await axios.post(`${this.BASE_URL}/auth/forgot-password`, { email });
            return response.data;
        } catch (error) {
            throw this.handleError(error);
        }
    }

    static async verifyPasswordResetCode(email, code) {
        try {
            const response = await axios.post(`${this.BASE_URL}/auth/verify-reset-code`, { email, code });
            return response.data;
        } catch (error) {
            throw this.handleError(error);
        }
    }

    static async resetPassword(email, code, newPassword) {
        try {
            const response = await axios.post(`${this.BASE_URL}/auth/reset-password`, {
                email,
                code,
                newPassword
            });
            return response.data;
        } catch (error) {
            throw this.handleError(error);
        }
    }

    /** GUEST ↔ HOST MESSAGES */
    static async getHostThreads() {
        const response = await axios.get(`${this.BASE_URL}/host-threads`, {
            headers: this.getHeader()
        });
        return response.data;
    }

    static async openHostThread(roomId) {
        const response = await axios.post(`${this.BASE_URL}/host-threads/rooms/${roomId}`, {}, {
            headers: this.getHeader()
        });
        return response.data;
    }

    static async getHostThreadMessages(threadId, page = 0, size = 50) {
        const response = await axios.get(
            `${this.BASE_URL}/host-threads/${threadId}/messages?page=${page}&size=${size}`,
            { headers: this.getHeader() }
        );
        return response.data;
    }

    static async sendHostThreadMessage(threadId, content) {
        const response = await axios.post(
            `${this.BASE_URL}/host-threads/${threadId}/messages`,
            { content },
            { headers: this.getHeader() }
        );
        return response.data;
    }

    /** CHAT */
    static async getChatConversations() {
        const response = await axios.get(`${this.BASE_URL}/chat/conversations`, {
            headers: this.getHeader()
        });
        return response.data;
    }

    static async createChatConversation(title) {
        const response = await axios.post(`${this.BASE_URL}/chat/conversations`, { title }, {
            headers: this.getHeader()
        });
        return response.data;
    }

    static async getChatMessages(conversationId, page = 0, size = 50) {
        const response = await axios.get(
            `${this.BASE_URL}/chat/conversations/${conversationId}/messages?page=${page}&size=${size}`,
            { headers: this.getHeader() }
        );
        return response.data;
    }

    static async sendChatMessage(conversationId, content) {
        const response = await axios.post(
            `${this.BASE_URL}/chat/conversations/${conversationId}/messages`,
            { content },
            { headers: { ...this.getHeader(), Accept: 'application/json' }, timeout: 35000 }
        );
        return response.data;
    }

    static async sendChatMessageStream(conversationId, content, onDelta) {
        const response = await fetch(
            `${this.BASE_URL}/chat/conversations/${conversationId}/messages`,
            {
                method: 'POST',
                headers: {
                    ...this.getHeader(),
                    Accept: 'text/event-stream'
                },
                credentials: 'include',
                body: JSON.stringify({ content }),
                signal: AbortSignal.timeout(35000)
            }
        );

        if (!response.ok || !response.body) {
            let message = 'Request failed';
            try {
                const payload = await response.json();
                message = payload.message || message;
            } catch (ignored) {
                message = response.statusText || message;
            }
            const error = new Error(message);
            error.response = { data: { message } };
            throw error;
        }

        const reader = response.body.getReader();
        const decoder = new TextDecoder();
        let buffer = '';
        let finalMessage = null;

        while (true) {
            const { value, done } = await reader.read();
            if (done) {
                break;
            }
            buffer += decoder.decode(value, { stream: true });
            const chunks = buffer.split('\n\n');
            buffer = chunks.pop() || '';
            for (const chunk of chunks) {
                const eventLine = chunk.split('\n').find((line) => line.startsWith('event:'));
                const dataLine = chunk.split('\n').find((line) => line.startsWith('data:'));
                if (!dataLine) {
                    continue;
                }
                const eventName = eventLine ? eventLine.slice(6).trim() : 'message';
                const data = JSON.parse(dataLine.slice(5).trim());
                if (eventName === 'delta' && data.text && onDelta) {
                    onDelta(data.text);
                }
                if (eventName === 'done') {
                    finalMessage = data.chatMessage || null;
                }
                if (eventName === 'error') {
                    const error = new Error(data.message || 'Request failed');
                    error.response = { data };
                    throw error;
                }
            }
        }

        return finalMessage;
    }

    static async deleteChatConversation(conversationId) {
        const response = await axios.delete(
            `${this.BASE_URL}/chat/conversations/${conversationId}`,
            { headers: this.getHeader() }
        );
        return response.data;
    }
}
// export default new ApiService();