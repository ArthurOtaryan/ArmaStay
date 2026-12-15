package com.armastay.ai.tools;

import com.armastay.ai.support.CityGeoCatalog;
import com.armastay.dto.RoomSearchCriteria;
import com.armastay.repository.RoomRepository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class NearbyRoomFallbackServiceTest {
    @Test
    void usesCatalogCoordinatesAndKeepsNonLocationFilters() {
        RoomRepository repository = mock(RoomRepository.class);
        when(repository.findDistinctCities()).thenReturn(List.of("Yerevan", "Sevan"));
        NearbyRoomFallbackService service =
                new NearbyRoomFallbackService(repository, new CityGeoCatalog());

        RoomSearchCriteria source = new RoomSearchCriteria();
        source.setCity("Abovyan");
        source.setApartmentRooms(2);
        source.setMinAvgRating(4.0);
        source.setMaxRoomPrice(java.math.BigDecimal.valueOf(80));

        NearbyRoomFallbackService.Origin origin = service.origin(source).orElseThrow();
        RoomSearchCriteria fallback = service.forOrigin(source, origin);

        assertEquals("Abovyan", origin.name());
        assertEquals(40.2739, origin.latitude(), 0.0001);
        assertEquals(44.6334, origin.longitude(), 0.0001);
        assertEquals(2, fallback.getApartmentRooms());
        assertEquals(4.0, fallback.getMinAvgRating());
        assertEquals(100.0, fallback.getRadiusKm());
        assertTrue(fallback.getNearLatitude() != null);
    }

    @Test
    void doesNotClaimObjectsForCatalogCityMissingFromDatabase() {
        RoomRepository repository = mock(RoomRepository.class);
        when(repository.findDistinctCities()).thenReturn(List.of("Yerevan"));
        NearbyRoomFallbackService service =
                new NearbyRoomFallbackService(repository, new CityGeoCatalog());

        RoomSearchCriteria criteria = new RoomSearchCriteria();
        criteria.setCity("Abovyan");

        assertTrue(!service.hasObjectsInRequestedLocation(criteria));
    }
}
