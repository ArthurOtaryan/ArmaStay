const NOMINATIM_BASE_URL = 'https://nominatim.openstreetmap.org';

class GeocodingService {
    static async getCoordinates(address) {
        try {
            const response = await fetch(
                `${NOMINATIM_BASE_URL}/search?format=json&q=${encodeURIComponent(address)}&limit=1&accept-language=en`
            );
            const data = await response.json();
            
            if (data && data.length > 0) {
                // Извлечение города из адреса
                const city = data[0].address?.city || 
                             data[0].address?.town || 
                             data[0].address?.village || 
                             data[0].address?.county || 
                             'Unknown';
                
                return {
                    latitude: parseFloat(data[0].lat),
                    longitude: parseFloat(data[0].lon),
                    displayName: data[0].display_name,
                    city: city
                };
            }
            throw new Error('Address not found');
        } catch (error) {
            throw new Error('Error getting coordinates: ' + error.message);
        }
    }

    static async getAddress(latitude, longitude) {
        try {
            const response = await fetch(
                `${NOMINATIM_BASE_URL}/reverse?format=json&lat=${latitude}&lon=${longitude}&accept-language=en`
            );
            const data = await response.json();
            
            if (data && data.display_name) {
                // Извлечение города из адреса
                const city = data.address?.city || 
                             data.address?.town || 
                             data.address?.village || 
                             data.address?.county || 
                             'Unknown';
                
                return {
                    address: data.display_name,
                    latitude: parseFloat(data.lat),
                    longitude: parseFloat(data.lon),
                    city: city
                };
            }
            throw new Error('Could not get address for these coordinates');
        } catch (error) {
            throw new Error('Error getting address: ' + error.message);
        }
    }
}

export default GeocodingService; 