import axios from 'axios';
import ApiService from './ApiService';

function authJsonHeaders() {
    return {
        ...ApiService.getAuthHeader(),
        'Content-Type': 'application/json'
    };
}

export async function closeLandlordDates(roomId, payload) {
    const response = await axios.post(
        `${ApiService.BASE_URL}/landlord/rooms/${roomId}/blocks`,
        payload,
        { headers: authJsonHeaders() }
    );
    return response.data;
}

export async function openLandlordDates(roomId, blockId) {
    const response = await axios.delete(
        `${ApiService.BASE_URL}/landlord/rooms/${roomId}/blocks/${blockId}`,
        { headers: ApiService.getAuthHeader() }
    );
    return response.data;
}
