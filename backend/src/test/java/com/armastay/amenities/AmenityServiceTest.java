package com.armastay.amenities;

import com.armastay.dto.AmenityDTO;
import com.armastay.entity.RoomAmenity;
import com.armastay.repository.ApprovedRoomAmenityRepository;
import com.armastay.repository.RoomAmenityRepository;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AmenityServiceTest {

    private final AmenityCatalog catalog = AmenityCatalog.shared();

    @Test
    void diffShowsAddedRemovedAndChangedDetails() {
        Map<String, String> before = new HashMap<>();
        before.put("WIFI", null);
        before.put("PARKING", "FREE");
        before.put("TONIR", null);
        Map<String, String> now = new HashMap<>();
        now.put("WIFI", "50");
        now.put("PARKING", "FREE");
        now.put("AIR_CONDITIONING", "ALL_ROOMS");
        now.put("GONE_FROM_CATALOG", null);

        Map<String, Object> diff = AmenityService.diff(catalog, before, now, "ru");

        assertEquals(List.of("AIR_CONDITIONING"), codes(diff.get("added")));
        assertEquals(List.of("TONIR"), codes(diff.get("removed")));
        assertEquals(List.of("WIFI"), codes(diff.get("changed")));
        Map<?, ?> wifi = (Map<?, ?>) ((List<?>) diff.get("changed")).get(0);
        assertEquals("50 Мбит/с", wifi.get("detailText"));
        assertEquals("Кондиционер", ((Map<?, ?>) ((List<?>) diff.get("added")).get(0)).get("label"));
        assertEquals(true, diff.get("hasChanges"));
        assertEquals(false, AmenityService.diff(catalog, before, before, "en").get("hasChanges"));
    }

    @Test
    void replaceWritesOnlyWhenSomethingChanged() {
        RoomAmenityRepository repository = mock(RoomAmenityRepository.class);
        AmenityService service = new AmenityService(repository, mock(ApprovedRoomAmenityRepository.class), catalog);
        when(repository.findByRoomId(7L)).thenReturn(List.of(new RoomAmenity(7L, "WIFI", null)));
        Map<String, String> same = new LinkedHashMap<>();
        same.put("WIFI", "");

        assertFalse(service.replace(7L, same), "blank detail = no detail");
        verify(repository, never()).deleteByRoomId(7L);

        same.put("PARKING", "PAID");
        assertTrue(service.replace(7L, same));
        verify(repository, times(1)).save(any(RoomAmenity.class));
        verify(repository, never()).delete(any(RoomAmenity.class));

        assertTrue(service.replace(7L, Map.of("KITCHEN", "")));
        verify(repository).delete(new RoomAmenity(7L, "WIFI", null));
    }

    @Test
    void cardsGetAmenitiesInCatalogOrderFromOneQuery() {
        RoomAmenityRepository repository = mock(RoomAmenityRepository.class);
        AmenityService service = new AmenityService(repository, mock(ApprovedRoomAmenityRepository.class), catalog);
        when(repository.findByRoomIdIn(List.of(1L, 2L))).thenReturn(List.of(
                new RoomAmenity(1L, "PARKING", "FREE"), new RoomAmenity(1L, "WIFI", null),
                new RoomAmenity(1L, "OLD_CODE", null)));

        Map<Long, List<AmenityDTO>> result = service.forRooms(List.of(1L, 2L));

        assertEquals(List.of("WIFI", "PARKING"), result.get(1L).stream().map(AmenityDTO::getCode).toList());
        assertTrue(result.get(2L).isEmpty());
        verify(repository, times(1)).findByRoomIdIn(any());
    }

    private static List<Object> codes(Object rows) {
        return ((List<?>) rows).stream().map(row -> (Object) ((Map<?, ?>) row).get("code")).toList();
    }
}
