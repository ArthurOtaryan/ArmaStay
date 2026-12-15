package com.armastay.amenities;

import com.armastay.dto.AmenityDTO;
import com.armastay.dto.Response;
import com.armastay.entity.Room;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.entity.User;
import com.armastay.repository.RoomRepository;
import com.armastay.service.implementations.AdminRoomService;
import com.armastay.service.implementations.LandlordRoomService;
import com.armastay.service.interfaces.IAmenityService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** AMN-2: amenity edits by the host go through moderation; the admin card shows the diff; approval snapshots. */
@ExtendWith(MockitoExtension.class)
class LandlordAmenitiesServiceTest {

    @Mock
    private RoomRepository roomRepository;
    @Mock
    private IAmenityService amenityService;

    @InjectMocks
    private LandlordRoomService landlordRoomService;

    private static User host(long id) {
        User user = new User();
        user.setId(id);
        user.setRole("LANDLORD");
        return user;
    }

    private static Room approvedRoom(User owner) {
        Room room = new Room();
        room.setId(7L);
        room.setOwner(owner);
        room.setModerationStatus(RoomModerationStatus.APPROVED);
        return room;
    }

    @Test
    void changedAmenitiesSendTheListingBackToModeration() {
        User owner = host(5L);
        Room room = approvedRoom(owner);
        when(roomRepository.findByIdAndOwnerIdWithImages(7L, 5L)).thenReturn(Optional.of(room));
        when(roomRepository.save(room)).thenReturn(room);
        when(amenityService.replace(7L, Map.of("AIR_CONDITIONING", "ALL_ROOMS"))).thenReturn(true);
        when(amenityService.forRoom(7L)).thenReturn(List.of(new AmenityDTO("AIR_CONDITIONING", "ALL_ROOMS")));

        Response response = landlordRoomService.setAmenities(owner, 7L, Map.of("AIR_CONDITIONING", "ALL_ROOMS"));

        assertEquals(200, response.getStatusCode());
        assertEquals(RoomModerationStatus.PENDING, room.getModerationStatus());
        assertEquals("AIR_CONDITIONING", response.getRoom().getAmenities().get(0).getCode());
    }

    @Test
    void sameAmenitiesKeepTheListingPublished() {
        User owner = host(5L);
        Room room = approvedRoom(owner);
        when(roomRepository.findByIdAndOwnerIdWithImages(7L, 5L)).thenReturn(Optional.of(room));
        when(amenityService.replace(7L, Map.of("WIFI", "100"))).thenReturn(false);

        assertEquals(200, landlordRoomService.setAmenities(owner, 7L, Map.of("WIFI", "100")).getStatusCode());
        assertEquals(RoomModerationStatus.APPROVED, room.getModerationStatus());
        verify(roomRepository, never()).save(any());
    }

    @Test
    void anotherHostsListingIsNotFound() {
        when(roomRepository.findByIdAndOwnerIdWithImages(7L, 6L)).thenReturn(Optional.empty());

        assertEquals(404, landlordRoomService.setAmenities(host(6L), 7L, Map.of("WIFI", "")).getStatusCode());
        verify(amenityService, never()).replace(anyLong(), any());
    }

    @Test
    void adminCardCarriesTheDiffAndApprovalTakesASnapshot() {
        AdminRoomService admin = new AdminRoomService();
        RoomRepository repository = mock(RoomRepository.class);
        IAmenityService amenities = mock(IAmenityService.class);
        ReflectionTestUtils.setField(admin, "roomRepository", repository);
        ReflectionTestUtils.setField(admin, "amenityService", amenities);
        Room room = approvedRoom(host(5L));
        room.setModerationStatus(RoomModerationStatus.PENDING);
        when(repository.findByIdWithImagesAndOwner(7L)).thenReturn(Optional.of(room));
        when(repository.save(room)).thenReturn(room);
        when(amenities.changesSinceApproval(7L, "en")).thenReturn(Map.of("hasChanges", true,
                "added", List.of(Map.of("code", "AIR_CONDITIONING")), "removed", List.of(), "changed", List.of()));

        Response card = admin.getRoom(7L);
        assertEquals(true, card.getRoom().getAmenityChanges().get("hasChanges"));

        assertEquals(200, admin.approveRoom(7L).getStatusCode());
        verify(amenities).snapshotApproved(7L);
    }
}
