package com.armastay.controller;


import com.armastay.ai.support.CityGeoCatalog;
import com.armastay.dto.Response;
import com.armastay.dto.RoomSearchCriteria;
import com.armastay.dto.RoomSearchSortBy;
import com.armastay.dto.StayRuleFields;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.StayTag;
import com.armastay.service.interfaces.IBookingService;
import com.armastay.service.interfaces.IRoomService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/rooms")
public class RoomController {

    @Autowired
    private IRoomService roomService;
    @Autowired
    private com.armastay.pricing.DemandService demandService;

    @Autowired
    private com.armastay.pricing.EventPriceReasons eventPriceReasons;
    @Autowired
    private com.armastay.reviews.ReviewSummaryService reviewSummaryService;
    @Autowired
    private com.armastay.pricing.NightlyPriceResolver nightlyPriceResolver;
    @Autowired
    private com.armastay.repository.RoomRepository roomRepository;
    @Autowired
    private IBookingService iBookingService;
    @Autowired
    private CityGeoCatalog cityGeoCatalog;
    @Autowired
    private com.armastay.amenities.AmenityCatalog amenityCatalog;
    /** Optional so hand-built tests work without favorites. */
    @Autowired(required = false)
    private com.armastay.service.interfaces.IFavoriteService favoriteService;

    /** isFavorite for the cards of one answer: at most one query. */
    private Response withFavorites(Response response) {
        if (favoriteService != null && response != null) {
            favoriteService.markFavorites(response.getRoomList());
            if (response.getRoom() != null) {
                favoriteService.markFavorites(List.of(response.getRoom()));
            }
        }
        return response;
    }


    @PostMapping("/add")
    @PreAuthorize("hasAuthority('ADMIN')")
    public ResponseEntity<Response> addNewRoom(
            @RequestParam(value = "photo", required = false) MultipartFile photo,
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
            @RequestParam(value = "hotelId", required = false) Long hotelId,
            @RequestParam(value = "apartmentRooms", required = false, defaultValue = "1") Integer apartmentRooms,
            @RequestParam(value = "propertyKind", required = false) String propertyKind,
            @RequestParam(value = "checkInTime", required = false) String checkInTime,
            @RequestParam(value = "checkOutTime", required = false) String checkOutTime,
            @RequestParam(value = "minNights", required = false) Integer minNights,
            @RequestParam(value = "cancellationPolicy", required = false) String cancellationPolicy,
            @RequestParam(value = "securityDeposit", required = false) BigDecimal securityDeposit
    ) {

        boolean house = PropertyKind.fromParam(propertyKind) == PropertyKind.HOUSE;
        if (photo == null || photo.isEmpty() || roomPrice == null || (!house && (roomType == null || roomType.isBlank()))) {
            Response response = new Response();
            response.setStatusCode(400);
            response.setMessage("Please provide values for all required fields(photo, roomType, roomPrice)");
            return ResponseEntity.status(response.getStatusCode()).body(response);
        }
        Response response = roomService.addNewRoom(
                photo, roomType, roomPrice, roomDescription, address, city, latitude, longitude,
                maxAdults, maxChildren, hotelName, hotelId, apartmentRooms, propertyKind,
                new StayRuleFields(checkInTime, checkOutTime, minNights, cancellationPolicy, securityDeposit)
        );
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @GetMapping("/all")
    public ResponseEntity<Response> getAllRooms(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size
    ) {
        Response response = withFavorites(roomService.getAllRooms(page, size));
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @GetMapping("/types")
    public List<String> getRoomTypes() {
        return roomService.getAllRoomTypes();
    }

    @GetMapping("/cities")
    public List<String> getCities() {
        return roomService.getAllCities();
    }

    @GetMapping("/geo-catalog")
    public ResponseEntity<Response> getGeoCatalog() {
        Response response = new Response();
        response.setStatusCode(200);
        response.setMessage("successful");
        response.setData(cityGeoCatalog.profiles().stream().map(profile -> {
            java.util.Map<String, Object> row = new java.util.LinkedHashMap<>();
            row.put("name", profile.name());
            row.put("marz", profile.marz());
            row.put("stayTags", profile.stayTags().stream().map(Enum::name).toList());
            return row;
        }).toList());
        return ResponseEntity.ok(response);
    }

    /** Public: the amenity catalog (categories, icons, en/ru/hy labels, details) for forms, filters and the room page. */
    @GetMapping("/amenities")
    public ResponseEntity<Response> getAmenityCatalog() {
        Response response = new Response();
        response.setStatusCode(200);
        response.setMessage("successful");
        response.setData((amenityCatalog != null ? amenityCatalog : com.armastay.amenities.AmenityCatalog.shared()).view());
        return ResponseEntity.ok(response);
    }

    @GetMapping("/search")
    public ResponseEntity<Response> searchRooms(
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String nearCity,
            @RequestParam(required = false) Double radiusKm,
            @RequestParam(required = false) String roomType,
            @RequestParam(required = false) String propertyKind,
            @RequestParam(required = false) String marz,
            @RequestParam(required = false) String stayTag,
            @RequestParam(required = false) Integer apartmentRooms,
            @RequestParam(required = false) BigDecimal minRoomPrice,
            @RequestParam(required = false) BigDecimal maxRoomPrice,
            @RequestParam(required = false) Double minAvgRating,
            @RequestParam(required = false) Integer minMaxAdults,
            @RequestParam(required = false) Integer minMaxChildren,
            @RequestParam(required = false) Boolean eventProtection,
            @RequestParam(required = false) String amenities,
            @RequestParam(required = false) String confirmedAspects,
            @RequestParam(defaultValue = "false") boolean excludeContradicted,
            @RequestParam(defaultValue = "false") boolean fairPriceOnly,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkInDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOutDate,
            @RequestParam(required = false) RoomSearchSortBy sortBy,
            @RequestParam(required = false) String sortDirection,
            @RequestParam(required = false) Integer limit,
            @RequestParam(required = false) Integer page
    ) {
        RoomSearchCriteria criteria = new RoomSearchCriteria();
        criteria.setCity(city);
        criteria.setNearCity(nearCity);
        criteria.setRadiusKm(radiusKm);
        criteria.setRoomType(roomType);
        criteria.setMarz(marz);
        try {
            criteria.setPropertyKind(PropertyKind.fromSearchParam(propertyKind));
            criteria.setStayTag(StayTag.fromParam(stayTag));
            // "WIFI,PARKING": every code must be in the catalog, otherwise 400.
            criteria.setAmenities((amenityCatalog != null ? amenityCatalog
                    : com.armastay.amenities.AmenityCatalog.shared()).parseCodes(amenities));
            // "NOISE,WIFI": confirmed by guests in the published honesty report (CON-1).
            criteria.setConfirmedAspects(com.armastay.honesty.HonestyAspect.parseList(confirmedAspects));
        } catch (IllegalArgumentException exception) {
            Response error = new Response(400, exception.getMessage());
            return ResponseEntity.status(400).body(error);
        }
        criteria.setApartmentRooms(apartmentRooms);
        criteria.setMinRoomPrice(minRoomPrice);
        criteria.setMaxRoomPrice(maxRoomPrice);
        criteria.setMinAvgRating(minAvgRating);
        criteria.setMinMaxAdults(minMaxAdults);
        criteria.setMinMaxChildren(minMaxChildren);
        criteria.setEventProtection(eventProtection);
        criteria.setExcludeContradicted(excludeContradicted);
        criteria.setFairPriceOnly(fairPriceOnly);
        criteria.setCheckInDate(checkInDate);
        criteria.setCheckOutDate(checkOutDate);
        criteria.setSortBy(sortBy);
        if (sortDirection != null && !sortDirection.isBlank()) {
            criteria.setSortDirection(Sort.Direction.fromString(sortDirection));
        }
        criteria.setLimit(limit);
        criteria.setPage(page);

        Response response = withFavorites(roomService.searchRooms(criteria));
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    /** Public: what guests praise and complain about (LLM summary of the reviews); data is null when there is none. */
    @GetMapping("/{roomId}/review-summary")
    public ResponseEntity<Response> getReviewSummary(@PathVariable Long roomId, @RequestParam(required = false) String lang) {
        Response response = new Response();
        response.setStatusCode(200);
        response.setMessage("successful");
        response.setData(reviewSummaryService.view(roomId, lang).orElse(null));
        return ResponseEntity.ok(response);
    }

    /** Public: the price of each night (base, or the event price the host accepted). Totals and Stripe use the same numbers. */
    @GetMapping("/{roomId}/nightly-prices")
    public ResponseEntity<Response> getNightlyPrices(
            @PathVariable Long roomId,
            @RequestParam @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate checkIn,
            @RequestParam @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate checkOut
    ) {
        Response response = new Response();
        if (!checkOut.isAfter(checkIn) || java.time.temporal.ChronoUnit.DAYS.between(checkIn, checkOut) > 366) {
            response.setStatusCode(400);
            response.setMessage("checkOut must be after checkIn (at most 366 nights)");
            return ResponseEntity.badRequest().body(response);
        }
        java.util.Optional<com.armastay.entity.Room> room = roomRepository.findById(roomId);
        if (room.isEmpty()) {
            response.setStatusCode(404);
            response.setMessage("Room Not Found");
            return ResponseEntity.status(404).body(response);
        }
        response.setStatusCode(200);
        response.setMessage("successful");
        response.setData(java.util.Map.of(
                "basePrice", room.get().getRoomPrice(),
                "nights", nightlyPriceResolver.nights(roomId, room.get().getRoomPrice(), checkIn, checkOut),
                "reasons", eventPriceReasons.forStay(room.get(), checkIn, checkOut)));
        return ResponseEntity.ok(response);
    }

    /** Public: dates of the stay with raised demand because of approved events nearby, and calmer dates. */
    @GetMapping("/{roomId}/demand")
    public ResponseEntity<Response> getRoomDemand(
            @PathVariable Long roomId,
            @RequestParam @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate checkIn,
            @RequestParam @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate checkOut
    ) {
        Response response = demandService.roomDemand(roomId, checkIn, checkOut);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @GetMapping("/room-by-id/{roomId}")
    public ResponseEntity<Response> getRoomById(@PathVariable Long roomId) {
        Response response = withFavorites(roomService.getRoomById(roomId));
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @GetMapping("/all-available-rooms")
    public ResponseEntity<Response> getAvailableRooms(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkInDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOutDate
    ) {
        Response response = roomService.getAllAvailableRooms(checkInDate, checkOutDate);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @GetMapping("/available-rooms-by-date-and-type")
    public ResponseEntity<Response> getAvailableRoomsByDateAndType(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkInDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOutDate,
            @RequestParam(required = false) String roomType
    ) {
        if (checkInDate == null || roomType == null || roomType.isBlank() || checkOutDate == null) {
            Response response = new Response();
            response.setStatusCode(400);
            response.setMessage("Please provide values for all fields(checkInDate, roomType,checkOutDate)");
            return ResponseEntity.status(response.getStatusCode()).body(response);
        }
        Response response = roomService.getAvailableRoomsByDataAndType(checkInDate, checkOutDate, roomType);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @PutMapping("/update/{roomId}")
    @PreAuthorize("hasAuthority('ADMIN')")
    public ResponseEntity<Response> updateRoom(@PathVariable Long roomId,
                                               @RequestParam(value = "photo", required = false) MultipartFile photo,
                                               @RequestParam(value = "roomType", required = false) String roomType,
                                               @RequestParam(value = "roomPrice", required = false) BigDecimal roomPrice,
                                               @RequestParam(value = "roomDescription", required = false) String roomDescription,
                                               @RequestParam(value = "address", required = false) String address,
                                               @RequestParam(value = "city", required = false) String city,
                                               @RequestParam(value = "latitude", required = false) Double latitude,
                                               @RequestParam(value = "longitude", required = false) Double longitude,
                                               @RequestParam(value = "hotelName", required = false) String hotelName,
                                               @RequestParam(value = "hotelId", required = false) Long hotelId,
                                               @RequestParam(value = "maxAdults", required = false) Integer maxAdults,
                                               @RequestParam(value = "maxChildren", required = false) Integer maxChildren,
                                               @RequestParam(value = "apartmentRooms", required = false) Integer apartmentRooms,
                                               @RequestParam(value = "propertyKind", required = false) String propertyKind,
                                               @RequestParam(value = "checkInTime", required = false) String checkInTime,
                                               @RequestParam(value = "checkOutTime", required = false) String checkOutTime,
                                               @RequestParam(value = "minNights", required = false) Integer minNights,
                                               @RequestParam(value = "cancellationPolicy", required = false) String cancellationPolicy,
                                               @RequestParam(value = "securityDeposit", required = false) BigDecimal securityDeposit
    ) {
        Response response = roomService.updateRoom(
                roomId, roomDescription, roomType, roomPrice, photo, address, city, latitude, longitude,
                hotelName, hotelId, maxAdults, maxChildren, apartmentRooms, propertyKind,
                new StayRuleFields(checkInTime, checkOutTime, minNights, cancellationPolicy, securityDeposit)
        );
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @DeleteMapping("/delete/{roomId}")
    @PreAuthorize("hasAuthority('ADMIN')")
    public ResponseEntity<Response> deleteRoom(@PathVariable Long roomId) {
        Response response = roomService.deleteRoom(roomId);
        return ResponseEntity.status(response.getStatusCode()).body(response);

    }


}
