package com.armastay.service.interfaces;

import com.armastay.dto.ImageReorderRequest;
import com.armastay.dto.Response;
import com.armastay.dto.StayBlockRequest;
import com.armastay.dto.StayRuleFields;
import com.armastay.entity.User;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;

public interface ILandlordRoomService {

    Response createRoom(User landlord, MultipartFile[] photos, String roomType, BigDecimal roomPrice,
                        String description, String address, String city, Double latitude, Double longitude,
                        int maxAdults, int maxChildren, String hotelName, Integer apartmentRooms, Integer primaryIndex,
                        String propertyKind, StayRuleFields stayRules);

    Response getMyRooms(User landlord);

    Response getMyRoom(User landlord, Long roomId);

    Response getCalendar(User landlord, Long roomId, Integer year, Integer month);

    Response closeDates(User landlord, Long roomId, StayBlockRequest request);

    Response openDates(User landlord, Long roomId, Long blockId);

    Response getIncomingBookings(User landlord);

    Response updateRoom(User landlord, Long roomId, String description, String roomType, BigDecimal roomPrice,
                        String address, String city, Double latitude, Double longitude, String hotelName,
                        Integer maxAdults, Integer maxChildren, Integer apartmentRooms, String propertyKind,
                        StayRuleFields stayRules);

    Response deleteRoom(User landlord, Long roomId);

    /** Turns event protection on or off for an own listing; no re-moderation, every change is logged (EVP-3). */
    Response setEventProtection(User landlord, Long roomId, boolean enabled);

    /**
     * Replaces the amenity ticks of an own listing (code → detail, validated by AmenityCatalog). A change sends the
     * listing back to moderation, like any other edit (AMN-2).
     */
    Response setAmenities(User landlord, Long roomId, java.util.Map<String, String> selection);

    Response addImages(User landlord, Long roomId, MultipartFile[] photos);

    Response deleteImage(User landlord, Long roomId, Long imageId);

    Response setPrimaryImage(User landlord, Long roomId, Long imageId);

    Response reorderImages(User landlord, Long roomId, ImageReorderRequest request);
}
