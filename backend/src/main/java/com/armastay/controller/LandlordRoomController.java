package com.armastay.controller;

import com.armastay.dto.ImageReorderRequest;
import com.armastay.dto.Response;
import com.armastay.dto.StayBlockRequest;
import com.armastay.dto.StayRuleFields;
import com.armastay.entity.User;
import com.armastay.security.AuthenticatedUserResolver;
import com.armastay.service.interfaces.IBookingService;
import com.armastay.service.interfaces.ILandlordRoomService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;

@RestController
@RequestMapping("/landlord/rooms")
@PreAuthorize("hasAuthority('LANDLORD')")
public class LandlordRoomController {

    @Autowired
    private ILandlordRoomService landlordRoomService;
    @Autowired
    private AuthenticatedUserResolver authenticatedUserResolver;
    @Autowired
    private IBookingService bookingService;
    @Autowired
    private com.armastay.events.EventProtectionService eventProtectionService;
    @Autowired
    private com.armastay.pricing.PriceSuggestionService priceSuggestionService;
    @Autowired(required = false)
    private com.armastay.amenities.AmenityCatalog amenityCatalog;

    @PostMapping
    public ResponseEntity<Response> createRoom(
            @RequestParam(value = "photos", required = false) MultipartFile[] photos,
            @RequestParam(value = "roomType", required = false) String roomType,
            @RequestParam(value = "roomPrice", required = false) BigDecimal roomPrice,
            @RequestParam(value = "roomDescription", required = false) String roomDescription,
            @RequestParam(value = "address", required = false) String address,
            @RequestParam(value = "city", required = false) String city,
            @RequestParam(value = "latitude", required = false) Double latitude,
            @RequestParam(value = "longitude", required = false) Double longitude,
            @RequestParam(value = "maxAdults", required = false, defaultValue = "1") int maxAdults,
            @RequestParam(value = "maxChildren", required = false, defaultValue = "0") int maxChildren,
            @RequestParam(value = "hotelName", required = false) String hotelName,
            @RequestParam(value = "apartmentRooms", required = false, defaultValue = "1") Integer apartmentRooms,
            @RequestParam(value = "primaryIndex", required = false) Integer primaryIndex,
            @RequestParam(value = "propertyKind", required = false) String propertyKind,
            @RequestParam(value = "checkInTime", required = false) String checkInTime,
            @RequestParam(value = "checkOutTime", required = false) String checkOutTime,
            @RequestParam(value = "minNights", required = false) Integer minNights,
            @RequestParam(value = "cancellationPolicy", required = false) String cancellationPolicy,
            @RequestParam(value = "securityDeposit", required = false) BigDecimal securityDeposit,
            @RequestParam(value = "amenities", required = false) String amenities
    ) {
        java.util.Map<String, String> selection;
        try {
            selection = parseAmenities(amenities);
        } catch (IllegalArgumentException exception) {
            return ResponseEntity.badRequest().body(new Response(400, exception.getMessage()));
        }
        User landlord = currentLandlord();
        Response response = landlordRoomService.createRoom(
                landlord, photos, roomType, roomPrice, roomDescription, address, city,
                latitude, longitude, maxAdults, maxChildren, hotelName, apartmentRooms, primaryIndex, propertyKind,
                new StayRuleFields(checkInTime, checkOutTime, minNights, cancellationPolicy, securityDeposit)
        );
        return ResponseEntity.status(response.getStatusCode()).body(withAmenities(landlord, response, selection));
    }

    /** "WIFI:100,PARKING:FREE" → code → detail; null when the request does not touch amenities. */
    private java.util.Map<String, String> parseAmenities(String amenities) {
        if (amenities == null) {
            return null;
        }
        com.armastay.amenities.AmenityCatalog catalog = amenityCatalog != null
                ? amenityCatalog : com.armastay.amenities.AmenityCatalog.shared();
        return catalog.parseSelection(amenities);
    }

    /** After a successful create/update: store the ticks (a change re-sends the listing to moderation). */
    private Response withAmenities(User landlord, Response saved, java.util.Map<String, String> selection) {
        if (selection == null || saved.getStatusCode() != 200 || saved.getRoom() == null || saved.getRoom().getId() == null) {
            return saved;
        }
        Response amenities = landlordRoomService.setAmenities(landlord, saved.getRoom().getId(), selection);
        if (amenities != null && amenities.getStatusCode() == 200 && amenities.getRoom() != null) {
            saved.getRoom().setAmenities(amenities.getRoom().getAmenities());
            saved.getRoom().setModerationStatus(amenities.getRoom().getModerationStatus());
        }
        return saved;
    }

    /** Body: {"amenities": "WIFI:100,PARKING:FREE"} (empty = none). A change re-sends the listing to moderation. */
    @PutMapping("/{roomId}/amenities")
    public ResponseEntity<Response> setAmenities(@PathVariable Long roomId, @RequestBody java.util.Map<String, String> body) {
        java.util.Map<String, String> selection;
        try {
            selection = parseAmenities(body == null || body.get("amenities") == null ? "" : body.get("amenities"));
        } catch (IllegalArgumentException exception) {
            return ResponseEntity.badRequest().body(new Response(400, exception.getMessage()));
        }
        Response response = landlordRoomService.setAmenities(currentLandlord(), roomId, selection);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @GetMapping
    public ResponseEntity<Response> getMyRooms() {
        Response response = landlordRoomService.getMyRooms(currentLandlord());
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @GetMapping("/bookings")
    public ResponseEntity<Response> getIncomingBookings() {
        Response response = landlordRoomService.getIncomingBookings(currentLandlord());
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @GetMapping("/{roomId:\\d+}")
    public ResponseEntity<Response> getMyRoom(@PathVariable Long roomId) {
        Response response = landlordRoomService.getMyRoom(currentLandlord(), roomId);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @GetMapping("/{roomId}/calendar")
    public ResponseEntity<Response> getCalendar(
            @PathVariable Long roomId,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month
    ) {
        Response response = landlordRoomService.getCalendar(currentLandlord(), roomId, year, month);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @PostMapping("/{roomId}/blocks")
    public ResponseEntity<Response> closeDates(
            @PathVariable Long roomId,
            @RequestBody StayBlockRequest request
    ) {
        Response response = landlordRoomService.closeDates(currentLandlord(), roomId, request);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @DeleteMapping("/{roomId}/blocks/{blockId}")
    public ResponseEntity<Response> openDates(@PathVariable Long roomId, @PathVariable Long blockId) {
        Response response = landlordRoomService.openDates(currentLandlord(), roomId, blockId);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @PutMapping("/{roomId}")
    public ResponseEntity<Response> updateRoom(
            @PathVariable Long roomId,
            @RequestParam(value = "roomType", required = false) String roomType,
            @RequestParam(value = "roomPrice", required = false) BigDecimal roomPrice,
            @RequestParam(value = "roomDescription", required = false) String roomDescription,
            @RequestParam(value = "address", required = false) String address,
            @RequestParam(value = "city", required = false) String city,
            @RequestParam(value = "latitude", required = false) Double latitude,
            @RequestParam(value = "longitude", required = false) Double longitude,
            @RequestParam(value = "hotelName", required = false) String hotelName,
            @RequestParam(value = "maxAdults", required = false) Integer maxAdults,
            @RequestParam(value = "maxChildren", required = false) Integer maxChildren,
            @RequestParam(value = "apartmentRooms", required = false) Integer apartmentRooms,
            @RequestParam(value = "propertyKind", required = false) String propertyKind,
            @RequestParam(value = "checkInTime", required = false) String checkInTime,
            @RequestParam(value = "checkOutTime", required = false) String checkOutTime,
            @RequestParam(value = "minNights", required = false) Integer minNights,
            @RequestParam(value = "cancellationPolicy", required = false) String cancellationPolicy,
            @RequestParam(value = "securityDeposit", required = false) BigDecimal securityDeposit,
            @RequestParam(value = "amenities", required = false) String amenities
    ) {
        java.util.Map<String, String> selection;
        try {
            selection = parseAmenities(amenities);
        } catch (IllegalArgumentException exception) {
            return ResponseEntity.badRequest().body(new Response(400, exception.getMessage()));
        }
        User landlord = currentLandlord();
        Response response = landlordRoomService.updateRoom(
                landlord, roomId, roomDescription, roomType, roomPrice, address, city,
                latitude, longitude, hotelName, maxAdults, maxChildren, apartmentRooms, propertyKind,
                new StayRuleFields(checkInTime, checkOutTime, minNights, cancellationPolicy, securityDeposit)
        );
        return ResponseEntity.status(response.getStatusCode()).body(withAmenities(landlord, response, selection));
    }

    /** Body: {"enabled": true}. Event protection on/off; does not send the listing back to moderation. */
    @PutMapping("/{roomId}/event-protection")
    public ResponseEntity<Response> setEventProtection(@PathVariable Long roomId, @RequestBody java.util.Map<String, Boolean> body) {
        boolean enabled = body != null && Boolean.TRUE.equals(body.get("enabled"));
        Response response = landlordRoomService.setEventProtection(currentLandlord(), roomId, enabled);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    /** Event protection cases on the host's listings (EVP-6). */
    @GetMapping("/protection-cases")
    public ResponseEntity<Response> protectionCases() {
        Response response = eventProtectionService.hostCases(currentLandlord());
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @DeleteMapping("/{roomId}")
    public ResponseEntity<Response> deleteRoom(@PathVariable Long roomId) {
        Response response = landlordRoomService.deleteRoom(currentLandlord(), roomId);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @PostMapping("/{roomId}/images")
    public ResponseEntity<Response> addImages(
            @PathVariable Long roomId,
            @RequestParam(value = "photos", required = false) MultipartFile[] photos
    ) {
        Response response = landlordRoomService.addImages(currentLandlord(), roomId, photos);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @DeleteMapping("/{roomId}/images/{imageId}")
    public ResponseEntity<Response> deleteImage(@PathVariable Long roomId, @PathVariable Long imageId) {
        Response response = landlordRoomService.deleteImage(currentLandlord(), roomId, imageId);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @PutMapping("/{roomId}/images/{imageId}/primary")
    public ResponseEntity<Response> setPrimaryImage(@PathVariable Long roomId, @PathVariable Long imageId) {
        Response response = landlordRoomService.setPrimaryImage(currentLandlord(), roomId, imageId);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @PutMapping("/{roomId}/images/reorder")
    public ResponseEntity<Response> reorderImages(
            @PathVariable Long roomId,
            @RequestBody ImageReorderRequest request
    ) {
        Response response = landlordRoomService.reorderImages(currentLandlord(), roomId, request);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @PostMapping("/bookings/{bookingId}/cancel")
    public ResponseEntity<Response> cancelIncomingBooking(@PathVariable Long bookingId) {
        Response response = bookingService.cancelByHost(bookingId, currentLandlord().getId());
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    /** Event-based price suggestions for the next 90 days; lang = en | ru | hy for the reason text. */
    @GetMapping("/{roomId}/price-suggestions")
    public ResponseEntity<Response> getPriceSuggestions(@PathVariable Long roomId, @RequestParam(required = false) String lang) {
        Response response = priceSuggestionService.list(currentLandlord(), roomId, lang);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @PostMapping("/{roomId}/price-suggestions/{suggestionId}/accept")
    public ResponseEntity<Response> acceptPriceSuggestion(@PathVariable Long roomId, @PathVariable Long suggestionId) {
        Response response = priceSuggestionService.decide(currentLandlord(), roomId, suggestionId, true);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @PostMapping("/{roomId}/price-suggestions/{suggestionId}/reject")
    public ResponseEntity<Response> rejectPriceSuggestion(@PathVariable Long roomId, @PathVariable Long suggestionId) {
        Response response = priceSuggestionService.decide(currentLandlord(), roomId, suggestionId, false);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @PostMapping("/{roomId}/price-suggestions/accept-all")
    public ResponseEntity<Response> acceptAllPriceSuggestions(@PathVariable Long roomId) {
        Response response = priceSuggestionService.acceptAll(currentLandlord(), roomId);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    private User currentLandlord() {
        return authenticatedUserResolver.requireCurrentUser();
    }
}
