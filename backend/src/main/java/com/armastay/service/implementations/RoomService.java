package com.armastay.service.implementations;

import com.armastay.dto.Response;
import com.armastay.dto.RoomDTO;
import com.armastay.dto.RoomSearchCriteria;
import com.armastay.dto.StayRuleFields;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.exception.OurException;
import com.armastay.pricing.ListingKindSupport;
import com.armastay.repository.BookingRepository;
import com.armastay.repository.ReviewRepository;
import com.armastay.repository.RoomRatingAggregate;
import com.armastay.repository.RoomRepository;
import com.armastay.security.UserRoles;
import com.armastay.service.CloudinaryService;
import com.armastay.service.interfaces.IAdminRoomService;
import com.armastay.service.interfaces.IRoomService;
import com.armastay.service.search.RoomSearchValidator;
import com.armastay.utils.ApartmentRooms;
import com.armastay.utils.ImageFiles;
import com.armastay.utils.ListingNumbers;
import com.armastay.utils.ListPage;
import com.armastay.utils.Utils;
import org.hibernate.Hibernate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class RoomService implements IRoomService {

    @Autowired
    private RoomRepository roomRepository;
    @Autowired
    private CloudinaryService cloudinaryService;
    @Autowired
    private RoomSearchValidator roomSearchValidator;
    @Autowired
    private ReviewRepository reviewRepository;
    @Autowired
    private HotelService hotelService;
    @Autowired
    private IAdminRoomService adminRoomService;
    /** Tells listing honesty that an approved listing's description changed (admin edit, no re-moderation). */
    @Autowired(required = false)
    private org.springframework.context.ApplicationEventPublisher eventPublisher;
    @Autowired
    private BookingRepository bookingRepository;
    /** Optional so hand-built tests work without it; then rooms carry no amenities. */
    @Autowired(required = false)
    private com.armastay.service.interfaces.IAmenityService amenityService;

    /** Optional so hand-built tests work without the traffic light; then fairPriceOnly is refused, not ignored. */
    @Autowired(required = false)
    private com.armastay.service.interfaces.IPriceFairnessService priceFairnessService;

    /** Optional so hand-built tests work without it; then no card has the "Checked by guests" badge. */
    @Autowired(required = false)
    private com.armastay.repository.ListingHonestyAspectRepository honestyAspectRepository;

    private static final int CALENDAR_YEARS_AHEAD = 2;
    /** Same size as the proximity search cap: far above any real result of one search. */
    private static final int FAIR_PRICE_CANDIDATE_CAP = 500;

    @Override
    @Transactional
    public Response addNewRoom(MultipartFile photo, String roomType, BigDecimal roomPrice, String description,
                             String address, String city, Double latitude, Double longitude, int maxAdults, int maxChildren,
                             String hotelName, Long hotelId, Integer apartmentRooms, String propertyKind, StayRuleFields stayRules) {
        Response response = new Response();

        try {
            ListingNumbers.require(roomPrice, maxAdults, maxChildren);
            ImageFiles.requireImage(photo);
            String imageUrl = cloudinaryService.uploadImage(photo);
            Room room = new Room();
            room.setRoomPrice(roomPrice);
            room.setRoomDescription(description);
            room.setAddress(address);
            room.setCity(ListingNumbers.canonicalCity(city));
            room.setLatitude(latitude);
            room.setLongitude(longitude);
            room.setMaxAdults(maxAdults);
            room.setMaxChildren(maxChildren);
            room.setMaxCapacity(maxAdults + maxChildren);
            room.setHotelName(hotelName);
            room.setApartmentRooms(ApartmentRooms.requireValidOrDefault(apartmentRooms));
            ListingKindSupport.applyOnCreate(room, parsePropertyKind(propertyKind), roomType, stayRules);
            hotelService.attachToRoom(room, hotelId, hotelName);
            room.setModerationStatus(RoomModerationStatus.APPROVED);
            room.setPrimaryPhoto(imageUrl, null);
            
            Room savedRoom = roomRepository.save(room);
            RoomDTO roomDTO = Utils.mapRoomEntityToRoomDTO(savedRoom);
            response.setStatusCode(200);
            response.setMessage("successful");
            response.setRoom(roomDTO);

        } catch (OurException e) {
            response.setStatusCode(400);
            response.setMessage(e.getMessage());
        } catch (Exception e) {
            response.setStatusCode(500);
            response.setMessage("Error saving a room");
        }
        return response;
    }

    @Override
    public List<String> getAllRoomTypes() {
        return roomRepository.findDistinctRoomTypes();
    }

    @Override
    public Response getAllRooms() {
        return getAllRooms(null, null);
    }

    @Override
    public Response getAllRooms(Integer page, Integer size) {
        Response response = new Response();

        try {
            Pageable pageable = ListPage.of(page, size);
            Page<Room> roomPage = isCurrentUserAdmin()
                    ? roomRepository.findAllWithCatalog(pageable)
                    : roomRepository.findByModerationStatusWithCatalog(RoomModerationStatus.APPROVED, pageable);
            List<RoomDTO> roomDTOList = Utils.mapRoomListEntityToRoomListDTO(roomPage.getContent());
            response.setStatusCode(200);
            response.setMessage("successful");
            response.setRoomList(roomDTOList);
            response.setTotalCount(roomPage.getTotalElements());

        } catch (Exception e) {
            response.setStatusCode(500);
            response.setMessage("Error retrieving rooms");
        }
        return response;
    }

    /**
     * Room.bookings and Room.reviews cascade on delete, so a plain deleteById would wipe paid
     * bookings without a refund. Use the admin path: it refuses rooms with live bookings and
     * removes the Cloudinary images.
     */
    @Override
    public Response deleteRoom(Long roomId) {
        return adminRoomService.deleteRoom(roomId);
    }

    @Override
    @Transactional
    public Response updateRoom(Long roomId, String description, String roomType, BigDecimal roomPrice,
                             MultipartFile photo, String address, String city, Double latitude, Double longitude,
                             String hotelName, Long hotelId, Integer maxAdults, Integer maxChildren, Integer apartmentRooms,
                             String propertyKind, StayRuleFields stayRules) {
        Response response = new Response();

        try {
            Room room = roomRepository.findById(roomId).orElseThrow(() -> new OurException("Room Not Found"));
            ListingNumbers.requireChanges(roomPrice, maxAdults, maxChildren);
            String imageUrl = null;
            if (photo != null && !photo.isEmpty()) {
                ImageFiles.requireImage(photo);
                imageUrl = cloudinaryService.uploadImage(photo);
            }
            if (roomPrice != null) room.setRoomPrice(roomPrice);
            boolean descriptionChanged = description != null && !description.equals(room.getRoomDescription());
            if (description != null) room.setRoomDescription(description);
            if (imageUrl != null) room.setPrimaryPhoto(imageUrl, null);
            if (address != null) room.setAddress(address);
            if (city != null) room.setCity(ListingNumbers.canonicalCity(city));
            if (latitude != null) room.setLatitude(latitude);
            if (longitude != null) room.setLongitude(longitude);
            if (hotelName != null) room.setHotelName(hotelName);
            if (maxAdults != null) {
                room.setMaxAdults(maxAdults);
                room.setMaxCapacity(maxAdults + (maxChildren != null ? maxChildren : room.getMaxChildren()));
            }
            if (maxChildren != null) {
                room.setMaxChildren(maxChildren);
                room.setMaxCapacity((maxAdults != null ? maxAdults : room.getMaxAdults()) + maxChildren);
            }
            Integer validApartmentRooms = ApartmentRooms.optionalValid(apartmentRooms);
            if (validApartmentRooms != null) {
                room.setApartmentRooms(validApartmentRooms);
            }
            ListingKindSupport.applyOnUpdate(
                    room,
                    propertyKind != null ? parsePropertyKind(propertyKind) : null,
                    roomType,
                    stayRules
            );
            hotelService.attachToRoom(room, hotelId, hotelName != null ? hotelName : room.getHotelName());

            Room updatedRoom = roomRepository.save(room);
            if (descriptionChanged && eventPublisher != null
                    && updatedRoom.getModerationStatus() == com.armastay.entity.RoomModerationStatus.APPROVED) {
                eventPublisher.publishEvent(new com.armastay.honesty.ListingDescriptionChangedEvent(updatedRoom.getId()));
            }
            RoomDTO roomDTO = Utils.mapRoomEntityToRoomDTO(updatedRoom);

            response.setStatusCode(200);
            response.setMessage("successful");
            response.setRoom(roomDTO);

        } catch (OurException e) {
            response.setStatusCode("Room Not Found".equals(e.getMessage()) ? 404 : 400);
            response.setMessage(e.getMessage());
        } catch (Exception e) {
            response.setStatusCode(500);
            response.setMessage("Error updating room");
        }
        return response;
    }

    @Override
    @Transactional
    public Response getRoomById(Long roomId) {
        Response response = new Response();

        try {
            // The calendar needs only stays that still block nights, not the whole booking history.
            Room room = roomRepository.findById(roomId)
                    .orElseThrow(() -> new OurException("Room Not Found"));
            Hibernate.initialize(room.getImages());
            if (room.getOwner() != null) {
                Hibernate.initialize(room.getOwner());
            }
            if (room.getStayBlocks() != null) {
                Hibernate.initialize(room.getStayBlocks());
            }
            if (room.getHotel() != null) {
                Hibernate.initialize(room.getHotel());
            }
            if (room.getModerationStatus() != RoomModerationStatus.APPROVED && !isCurrentUserAdmin()) {
                throw new OurException("Room Not Found");
            }
            LocalDate today = LocalDate.now(ZoneId.of("Asia/Yerevan"));
            List<com.armastay.entity.Booking> upcoming = bookingRepository.findDateOverlaps(
                    room.getId(), today, today.plusYears(CALENDAR_YEARS_AHEAD));
            RoomDTO roomDTO = Utils.mapRoomEntityToRoomDTOPlusBookings(room, upcoming);
            roomDTO.setSiblingRooms(hotelService.siblingRooms(room));
            if (amenityService != null) {
                roomDTO.setAmenities(amenityService.forRoom(room.getId()));
            }
            response.setStatusCode(200);
            response.setMessage("successful");
            response.setRoom(roomDTO);

        } catch (OurException e) {
            response.setStatusCode(404);
            response.setMessage(e.getMessage());
        } catch (Exception e) {
            response.setStatusCode(500);
            response.setMessage("Error retrieving room");
        }
        return response;
    }

    private Instant pendingCutoff() {
        return Instant.now().minus(BookingStatus.PENDING_HOLD);
    }

    @Override
    public Response getAvailableRoomsByDataAndType(LocalDate checkInDate, LocalDate checkOutDate, String roomType) {
        Response response = new Response();

        try {
            List<Room> availableRooms = roomRepository.findAvailableRoomsByDatesAndTypes(
                    checkInDate, checkOutDate, roomType, pendingCutoff());
            List<RoomDTO> roomDTOList = Utils.mapRoomListEntityToRoomListDTO(availableRooms);
            response.setStatusCode(200);
            response.setMessage("successful");
            response.setRoomList(roomDTOList);

        } catch (Exception e) {
            response.setStatusCode(500);
            response.setMessage("Error retrieving available rooms");
        }
        return response;
    }

    @Override
    public Response getAllAvailableRooms(LocalDate checkInDate, LocalDate checkOutDate) {
        Response response = new Response();

        if (checkInDate == null || checkOutDate == null || !checkOutDate.isAfter(checkInDate)) {
            response.setStatusCode(400);
            response.setMessage("Please provide a valid check-in and check-out date");
            return response;
        }

        try {
            List<Room> roomList = roomRepository.findAvailableRoomsByDates(checkInDate, checkOutDate, pendingCutoff());
            List<RoomDTO> roomDTOList = Utils.mapRoomListEntityToRoomListDTO(roomList);
            response.setStatusCode(200);
            response.setMessage("successful");
            response.setRoomList(roomDTOList);

        } catch (OurException e) {
            response.setStatusCode(404);
            response.setMessage(e.getMessage());
        } catch (Exception e) {
            response.setStatusCode(500);
            response.setMessage("Error retrieving available rooms");
        }
        return response;
    }

    @Override
    public List<String> getAllCities() {
        return roomRepository.findDistinctCities();
    }

    @Override
    public Response searchRooms(RoomSearchCriteria criteria) {
        Response response = new Response();

        try {
            RoomSearchCriteria validatedCriteria = roomSearchValidator.validateAndNormalize(criteria);
            if (validatedCriteria.isFairPriceOnly()) {
                searchFairPriced(validatedCriteria, response);
                return response;
            }
            List<Room> rooms = roomRepository.searchRooms(validatedCriteria);
            List<RoomDTO> roomDTOList = mapRoomsWithRatings(rooms, validatedCriteria);
            response.setStatusCode(200);
            response.setMessage("successful");
            response.setRoomList(roomDTOList);
            response.setTotalCount(roomRepository.countRooms(validatedCriteria));
        } catch (OurException e) {
            response.setStatusCode(400);
            response.setMessage(e.getMessage());
        } catch (Exception e) {
            response.setStatusCode(500);
            response.setMessage("Error searching rooms");
        }
        return response;
    }

    /**
     * GREEN listings only (CON-1). The colour is computed, not stored, so every match of the SQL filters is judged in one
     * pass and the page is cut afterwards: the count and the pages stay correct, and the query count stays constant.
     */
    private void searchFairPriced(RoomSearchCriteria criteria, Response response) {
        if (priceFairnessService == null) {
            throw new OurException("The fair price filter is turned off");
        }
        int limit = criteria.getLimit();
        int page = criteria.getPage() == null || criteria.getPage() < 0 ? 0 : criteria.getPage();
        List<Room> matches;
        criteria.setLimit(FAIR_PRICE_CANDIDATE_CAP);
        criteria.setPage(0);
        try {
            matches = roomRepository.searchRooms(criteria);
        } finally {
            criteria.setLimit(limit);
            criteria.setPage(page);
        }
        java.util.Set<Long> green;
        try {
            green = priceFairnessService.greenIds(matches.stream().map(Room::getId).toList(),
                    criteria.getCheckInDate(), criteria.getCheckOutDate(), criteria.getMinMaxAdults());
        } catch (IllegalArgumentException exception) {
            throw new OurException(exception.getMessage());
        }
        List<Room> fair = matches.stream().filter(room -> green.contains(room.getId())).toList();
        List<Room> shown = fair.stream().skip((long) page * limit).limit(limit).toList();
        response.setStatusCode(200);
        response.setMessage("successful");
        response.setRoomList(mapRoomsWithRatings(shown, criteria));
        response.setTotalCount((long) fair.size());
    }

    private List<RoomDTO> mapRoomsWithRatings(List<Room> rooms, RoomSearchCriteria criteria) {
        if (rooms.isEmpty()) {
            return List.of();
        }

        List<Long> roomIds = rooms.stream().map(Room::getId).toList();
        Map<Long, RoomRatingAggregate> ratingsByRoomId = reviewRepository.findRatingAggregatesByRoomIds(roomIds)
                .stream()
                .collect(Collectors.toMap(RoomRatingAggregate::getRoomId, Function.identity()));

        boolean proximity = criteria != null
                && criteria.getNearLatitude() != null
                && criteria.getNearLongitude() != null;
        // Amenities of the whole page in one query, like the ratings above (no N+1).
        Map<Long, List<com.armastay.dto.AmenityDTO>> amenitiesByRoomId = amenityService == null
                ? Map.of() : amenityService.forRooms(roomIds);

        java.util.Set<Long> guestChecked = honestyAspectRepository == null ? java.util.Set.of()
                : honestyAspectRepository.findGuestChecked(roomIds,
                com.armastay.service.search.HonestRank.BADGE_MIN_INDEX,
                com.armastay.service.search.HonestRank.BADGE_MIN_CONFIRMED);
        com.armastay.service.search.TownRatings townRatings =
                ratingsByRoomId.keySet().containsAll(roomIds) ? null : roomRepository.townRatings();

        return rooms.stream().map(room -> {
            RoomDTO roomDTO = Utils.mapRoomEntityToRoomDTO(room);
            roomDTO.setGuestChecked(guestChecked.contains(room.getId()));
            if (amenityService != null) {
                roomDTO.setAmenities(amenitiesByRoomId.getOrDefault(room.getId(), List.of()));
            }
            RoomRatingAggregate aggregate = ratingsByRoomId.get(room.getId());
            if (aggregate != null) {
                roomDTO.setAvgRating(aggregate.getAvgRating());
                roomDTO.setReviewCount(aggregate.getReviewCount());
            } else {
                roomDTO.setReviewCount(0L);
                // Only a real average of this town: the catalog's average takes part in the order, but is not shown.
                Double town = townRatings == null || room.getCity() == null ? null : townRatings.byTown().get(room.getCity());
                roomDTO.setTownRating(town == null ? null : Math.round(town * 10) / 10.0);
            }
            if (proximity && room.getLatitude() != null && room.getLongitude() != null) {
                double km = com.armastay.ai.support.GeoDistance.km(
                        criteria.getNearLatitude(),
                        criteria.getNearLongitude(),
                        room.getLatitude(),
                        room.getLongitude()
                );
                roomDTO.setDistanceKm(Math.round(km * 10.0) / 10.0);
            }
            return roomDTO;
        }).toList();
    }

    private boolean isCurrentUserAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> UserRoles.ADMIN.equals(authority.getAuthority()));
    }

    private PropertyKind parsePropertyKind(String value) {
        try {
            return PropertyKind.fromParam(value);
        } catch (IllegalArgumentException exception) {
            throw new OurException(exception.getMessage());
        }
    }

}
