package com.armastay.service.implementations;

import com.armastay.booking.ListingOccupancy;
import com.armastay.booking.StayClosedDates;
import com.armastay.dto.ImageOrderItem;
import com.armastay.dto.ImageReorderRequest;
import com.armastay.dto.ListingCalendarDTO;
import com.armastay.dto.Response;
import com.armastay.dto.RoomDTO;
import com.armastay.dto.StayBlockRequest;
import com.armastay.dto.StayRuleFields;
import com.armastay.entity.Booking;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.Room;
import com.armastay.entity.RoomImage;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.StayBlock;
import com.armastay.entity.StayBlockReason;
import com.armastay.entity.User;
import com.armastay.exception.OurException;
import com.armastay.pricing.ListingKindSupport;
import com.armastay.repository.BookingRepository;
import com.armastay.repository.HostThreadMessageRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.repository.StayBlockRepository;
import com.armastay.service.CloudinaryService;
import com.armastay.service.CloudinaryUploadResult;
import com.armastay.service.interfaces.ILandlordRoomService;
import com.armastay.utils.ListingNumbers;
import com.armastay.utils.ApartmentRooms;
import com.armastay.utils.ImageFiles;
import com.armastay.utils.Utils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class LandlordRoomService implements ILandlordRoomService {

    static final int MAX_IMAGES_PER_ROOM = 10;

    @Autowired
    private RoomRepository roomRepository;
    @Autowired
    private BookingRepository bookingRepository;
    @Autowired
    private StayBlockRepository stayBlockRepository;
    @Autowired
    private HostThreadMessageRepository hostThreadMessageRepository;
    @Autowired
    private CloudinaryService cloudinaryService;
    @Autowired(required = false)
    private com.armastay.repository.RoomProtectionLogRepository protectionLogRepository;
    @Autowired(required = false)
    private com.armastay.service.interfaces.IAmenityService amenityService;

    @Override
    @Transactional
    public Response createRoom(User landlord, MultipartFile[] photos, String roomType, BigDecimal roomPrice,
                               String description, String address, String city, Double latitude, Double longitude,
                               int maxAdults, int maxChildren, String hotelName, Integer apartmentRooms, Integer primaryIndex,
                               String propertyKind, StayRuleFields stayRules) {
        Response response = new Response();
        try {
            List<MultipartFile> files = nonEmptyPhotos(photos);
            if (files.isEmpty()) {
                throw new OurException("Please upload at least one photo");
            }
            if (files.size() > MAX_IMAGES_PER_ROOM) {
                throw new OurException("A listing can have at most " + MAX_IMAGES_PER_ROOM + " photos");
            }
            requireText(hotelName, "Please provide a name for the listing");
            requireText(city, "Please provide a city");
            requireText(address, "Please provide an address");
            if (roomPrice == null) {
                throw new OurException("Please provide a price");
            }
            ListingNumbers.require(roomPrice, maxAdults, maxChildren);

            Room room = new Room();
            room.setOwner(landlord);
            room.setModerationStatus(RoomModerationStatus.PENDING);
            room.setHotelName(hotelName.trim());
            room.setRoomPrice(roomPrice);
            room.setRoomDescription(description);
            room.setAddress(address.trim());
            room.setCity(ListingNumbers.canonicalCity(city));
            room.setLatitude(latitude);
            room.setLongitude(longitude);
            room.setMaxAdults(maxAdults);
            room.setMaxChildren(maxChildren);
            room.setMaxCapacity(maxAdults + maxChildren);
            room.setApartmentRooms(ApartmentRooms.requireValidOrDefault(apartmentRooms));
            ListingKindSupport.applyOnCreate(room, parsePropertyKind(propertyKind), roomType, stayRules);

            int primary = primaryIndex == null ? 0 : primaryIndex;
            if (primary < 0 || primary >= files.size()) {
                primary = 0;
            }

            for (int i = 0; i < files.size(); i++) {
                addUploadedImage(room, files.get(i), i, i == primary);
            }

            Room saved = roomRepository.save(room);
            response.setStatusCode(200);
            response.setMessage("successful");
            response.setRoom(Utils.mapRoomEntityToRoomDTO(saved));
        } catch (OurException e) {
            return error(e);
        } catch (Exception e) {
            return serverError("Error creating listing");
        }
        return response;
    }

    @Override
    public Response getMyRooms(User landlord) {
        Response response = new Response();
        try {
            List<Room> rooms = roomRepository.findByOwnerIdOrderByIdDesc(landlord.getId());
            List<RoomDTO> cards = Utils.mapRoomListEntityToRoomListDTO(rooms);
            attachCardFacts(landlord, cards);
            response.setStatusCode(200);
            response.setMessage("successful");
            response.setRoomList(cards);
        } catch (Exception e) {
            return serverError("Error retrieving listings");
        }
        return response;
    }

    private void attachCardFacts(User landlord, List<RoomDTO> rooms) {
        if (landlord == null || landlord.getId() == null || rooms == null || rooms.isEmpty()) {
            return;
        }
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Yerevan"));
        Map<Long, LocalDate> arrivals = new HashMap<>();
        for (Object[] row : bookingRepository.findNextCheckInByOwner(landlord.getId(), today)) {
            if (row == null || row.length < 2 || row[0] == null || row[1] == null) {
                continue;
            }
            arrivals.put(((Number) row[0]).longValue(), (LocalDate) row[1]);
        }
        Map<Long, Long> unread = new HashMap<>();
        for (Object[] row : hostThreadMessageRepository.countUnreadForHostByRoom(landlord.getId())) {
            if (row == null || row.length < 2 || row[0] == null || row[1] == null) {
                continue;
            }
            unread.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
        }
        for (RoomDTO room : rooms) {
            if (room.getId() == null) {
                continue;
            }
            room.setNextCheckIn(arrivals.get(room.getId()));
            room.setUnreadMessages(unread.getOrDefault(room.getId(), 0L));
        }
    }

    @Override
    public Response getMyRoom(User landlord, Long roomId) {
        Response response = new Response();
        try {
            Room room = requireOwnedRoom(landlord, roomId);
            response.setStatusCode(200);
            response.setMessage("successful");
            response.setRoom(withAmenities(Utils.mapRoomEntityToRoomDTO(room)));
        } catch (OurException e) {
            return error(e);
        } catch (Exception e) {
            return serverError("Error retrieving listing");
        }
        return response;
    }

    @Override
    public Response getCalendar(User landlord, Long roomId, Integer year, Integer month) {
        Response response = new Response();
        try {
            Room room = requireOwnedRoom(landlord, roomId);
            YearMonth calendarMonth = ListingOccupancy.resolveMonth(year, month, YearMonth.now());
            List<Booking> bookings = bookingRepository.findByRoomId(room.getId());
            ListingCalendarDTO calendar = ListingOccupancy.toCalendar(
                    room.getId(), calendarMonth, bookings, LocalDate.now());
            StayClosedDates.applyToCalendar(
                    calendar, stayBlockRepository.findByRoomIdOrderByStartDateAsc(room.getId()));
            response.setStatusCode(200);
            response.setMessage("successful");
            response.setData(calendar);
        } catch (IllegalArgumentException exception) {
            response.setStatusCode(400);
            response.setMessage(exception.getMessage());
        } catch (OurException e) {
            return error(e);
        } catch (Exception e) {
            return serverError("Error retrieving calendar");
        }
        return response;
    }

    // READ COMMITTED: the overlap check runs after the room lock and must see bookings committed
    // meanwhile. MySQL's default REPEATABLE READ would read a snapshot from the first query.
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Response closeDates(User landlord, Long roomId, StayBlockRequest request) {
        Response response = new Response();
        try {
            Room room = requireOwnedRoom(landlord, roomId);
            roomRepository.findByIdForUpdate(room.getId())
                    .orElseThrow(() -> new OurException("Room Not Found"));
            if (request == null || request.getStartDate() == null || request.getEndDate() == null) {
                throw new OurException("Choose the first and last closed night");
            }
            LocalDate start = request.getStartDate();
            LocalDate end = request.getEndDate();
            if (!start.isBefore(end)) {
                throw new OurException("Choose at least one night to close");
            }
            if (!end.isAfter(LocalDate.now())) {
                throw new OurException("Closed nights must include today or a future night");
            }
            int nights = StayClosedDates.nightCount(start, end);
            if (nights > StayClosedDates.MAX_NIGHTS) {
                throw new OurException("Close at most " + StayClosedDates.MAX_NIGHTS + " nights at a time");
            }
            StayBlockReason reason = StayBlockReason.fromParam(request.getReason());
            List<Booking> bookings = bookingRepository.findByRoomId(room.getId());
            boolean booked = bookings.stream()
                    .filter(Booking::occupiesDates)
                    .anyMatch(booking -> StayClosedDates.rangesOverlap(
                            start, end, booking.getCheckInDate(), booking.getCheckOutDate()));
            if (booked) {
                throw new OurException("Those nights already have a booking");
            }
            if (stayBlockRepository.existsOverlapping(room.getId(), start, end)) {
                throw new OurException("Those nights are already closed");
            }
            StayBlock block = new StayBlock();
            block.setRoom(room);
            block.setStartDate(start);
            block.setEndDate(end);
            block.setReason(reason);
            block.setCreatedAt(java.time.Instant.now());
            StayBlock saved = stayBlockRepository.save(block);
            response.setStatusCode(200);
            response.setMessage("successful");
            response.setData(StayClosedDates.toDto(saved));
        } catch (IllegalArgumentException exception) {
            response.setStatusCode(400);
            response.setMessage(exception.getMessage());
        } catch (OurException e) {
            return error(e);
        } catch (Exception e) {
            return serverError("Error closing dates");
        }
        return response;
    }

    @Override
    @Transactional
    public Response openDates(User landlord, Long roomId, Long blockId) {
        Response response = new Response();
        try {
            StayBlock block = stayBlockRepository.findByIdAndRoomIdAndOwnerId(blockId, roomId, landlord.getId())
                    .orElseThrow(() -> new OurException("Closed dates not found"));
            stayBlockRepository.delete(block);
            response.setStatusCode(200);
            response.setMessage("successful");
        } catch (OurException e) {
            return error(e);
        } catch (Exception e) {
            return serverError("Error opening dates");
        }
        return response;
    }

    @Override
    public Response getIncomingBookings(User landlord) {
        Response response = new Response();
        try {
            List<Booking> bookings = bookingRepository.findIncomingByOwnerId(landlord.getId());
            response.setStatusCode(200);
            response.setMessage("successful");
            response.setBookingList(Utils.mapBookingListEntityToBookingListDTOPlusRoomsAndUsers(bookings));
        } catch (Exception e) {
            return serverError("Error retrieving incoming bookings");
        }
        return response;
    }

    @Override
    @Transactional
    public Response updateRoom(User landlord, Long roomId, String description, String roomType, BigDecimal roomPrice,
                               String address, String city, Double latitude, Double longitude, String hotelName,
                               Integer maxAdults, Integer maxChildren, Integer apartmentRooms, String propertyKind,
                               StayRuleFields stayRules) {
        Response response = new Response();
        try {
            Room room = requireOwnedRoom(landlord, roomId);
            ListingNumbers.requireChanges(roomPrice, maxAdults, maxChildren);
            if (hotelName != null) room.setHotelName(hotelName);
            if (roomPrice != null) room.setRoomPrice(roomPrice);
            if (description != null) room.setRoomDescription(description);
            if (address != null) room.setAddress(address);
            if (city != null) room.setCity(ListingNumbers.canonicalCity(city));
            if (latitude != null) room.setLatitude(latitude);
            if (longitude != null) room.setLongitude(longitude);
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
            room.setModerationStatus(RoomModerationStatus.PENDING);
            Room saved = roomRepository.save(room);
            response.setStatusCode(200);
            response.setMessage("successful");
            response.setRoom(Utils.mapRoomEntityToRoomDTO(saved));
        } catch (OurException e) {
            return error(e);
        } catch (Exception e) {
            return serverError("Error updating listing");
        }
        return response;
    }

    @Override
    @Transactional
    public Response deleteRoom(User landlord, Long roomId) {
        Response response = new Response();
        try {
            Room room = requireOwnedRoom(landlord, roomId);
            if (bookingRepository.existsByRoomIdAndStatusNot(room.getId(), BookingStatus.CANCELLED)) {
                throw new OurException("Cannot delete listing with existing bookings");
            }
            for (RoomImage image : new ArrayList<>(room.getImages())) {
                cloudinaryService.deleteImage(image.getCloudinaryPublicId());
            }
            roomRepository.delete(room);
            response.setStatusCode(200);
            response.setMessage("successful");
        } catch (OurException e) {
            return error(e);
        } catch (Exception e) {
            return serverError("Error deleting listing");
        }
        return response;
    }

    @Override
    @Transactional
    public Response addImages(User landlord, Long roomId, MultipartFile[] photos) {
        Response response = new Response();
        try {
            Room room = requireOwnedRoom(landlord, roomId);
            List<MultipartFile> files = nonEmptyPhotos(photos);
            if (files.isEmpty()) {
                throw new OurException("Please upload at least one photo");
            }
            if (room.getImages().size() + files.size() > MAX_IMAGES_PER_ROOM) {
                throw new OurException("A listing can have at most " + MAX_IMAGES_PER_ROOM + " photos");
            }
            int nextOrder = room.getImages().stream()
                    .mapToInt(RoomImage::getDisplayOrder)
                    .max()
                    .orElse(-1) + 1;
            boolean hasPrimary = room.getImages().stream().anyMatch(RoomImage::isPrimary);
            for (int i = 0; i < files.size(); i++) {
                addUploadedImage(room, files.get(i), nextOrder + i, !hasPrimary && i == 0);
            }
            room.setModerationStatus(RoomModerationStatus.PENDING);
            Room saved = roomRepository.save(room);
            response.setStatusCode(200);
            response.setMessage("successful");
            response.setRoom(Utils.mapRoomEntityToRoomDTO(saved));
        } catch (OurException e) {
            return error(e);
        } catch (Exception e) {
            return serverError("Error adding photos");
        }
        return response;
    }

    @Override
    @Transactional
    public Response deleteImage(User landlord, Long roomId, Long imageId) {
        Response response = new Response();
        try {
            Room room = requireOwnedRoom(landlord, roomId);
            RoomImage image = findImage(room, imageId);
            if (room.getImages().size() <= 1) {
                throw new OurException("Cannot delete the last photo");
            }
            boolean wasPrimary = image.isPrimary();
            cloudinaryService.deleteImage(image.getCloudinaryPublicId());
            room.getImages().remove(image);
            image.setRoom(null);
            if (wasPrimary) {
                RoomImage nextPrimary = room.getImages().stream()
                        .min(Comparator.comparingInt(RoomImage::getDisplayOrder))
                        .orElseThrow(() -> new OurException("Image Not Found"));
                nextPrimary.setPrimary(true);
                room.setRoomPhotoUrl(nextPrimary.getUrl());
            }
            room.setModerationStatus(RoomModerationStatus.PENDING);
            Room saved = roomRepository.save(room);
            response.setStatusCode(200);
            response.setMessage("successful");
            response.setRoom(Utils.mapRoomEntityToRoomDTO(saved));
        } catch (OurException e) {
            return error(e);
        } catch (Exception e) {
            return serverError("Error deleting photo");
        }
        return response;
    }

    @Override
    @Transactional
    public Response setPrimaryImage(User landlord, Long roomId, Long imageId) {
        Response response = new Response();
        try {
            Room room = requireOwnedRoom(landlord, roomId);
            RoomImage image = findImage(room, imageId);
            room.getImages().forEach(item -> item.setPrimary(false));
            image.setPrimary(true);
            room.setRoomPhotoUrl(image.getUrl());
            Room saved = roomRepository.save(room);
            response.setStatusCode(200);
            response.setMessage("successful");
            response.setRoom(Utils.mapRoomEntityToRoomDTO(saved));
        } catch (OurException e) {
            return error(e);
        } catch (Exception e) {
            return serverError("Error setting primary photo");
        }
        return response;
    }

    @Override
    @Transactional
    public Response reorderImages(User landlord, Long roomId, ImageReorderRequest request) {
        Response response = new Response();
        try {
            Room room = requireOwnedRoom(landlord, roomId);
            if (request == null || request.getImages() == null || request.getImages().isEmpty()) {
                throw new OurException("Please provide image order");
            }
            Map<Long, RoomImage> byId = room.getImages().stream()
                    .collect(Collectors.toMap(RoomImage::getId, image -> image));
            Set<Long> requestedIds = request.getImages().stream()
                    .map(ImageOrderItem::getImageId)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());
            if (requestedIds.size() != room.getImages().size() || !requestedIds.containsAll(byId.keySet())) {
                throw new OurException("Image order must include every photo of this listing");
            }
            for (ImageOrderItem item : request.getImages()) {
                if (item.getDisplayOrder() == null) {
                    throw new OurException("displayOrder is required");
                }
                byId.get(item.getImageId()).setDisplayOrder(item.getDisplayOrder());
            }
            Room saved = roomRepository.save(room);
            response.setStatusCode(200);
            response.setMessage("successful");
            response.setRoom(Utils.mapRoomEntityToRoomDTO(saved));
        } catch (OurException e) {
            return error(e);
        } catch (Exception e) {
            return serverError("Error reordering photos");
        }
        return response;
    }

    @Override
    @Transactional
    public Response setAmenities(User landlord, Long roomId, java.util.Map<String, String> selection) {
        try {
            Room room = requireOwnedRoom(landlord, roomId);
            if (amenityService != null && amenityService.replace(room.getId(), selection)) {
                // Like any edit: guests see the change only after an admin approves it.
                room.setModerationStatus(RoomModerationStatus.PENDING);
                room = roomRepository.save(room);
            }
            Response response = new Response();
            response.setStatusCode(200);
            response.setMessage("successful");
            response.setRoom(withAmenities(Utils.mapRoomEntityToRoomDTO(room)));
            return response;
        } catch (OurException e) {
            return error(e);
        }
    }

    private com.armastay.dto.RoomDTO withAmenities(com.armastay.dto.RoomDTO dto) {
        if (amenityService != null && dto != null && dto.getId() != null) {
            dto.setAmenities(amenityService.forRoom(dto.getId()));
        }
        return dto;
    }

    @Override
    @Transactional
    public Response setEventProtection(User landlord, Long roomId, boolean enabled) {
        try {
            Room room = requireOwnedRoom(landlord, roomId);
            if (room.isEventProtection() != enabled) {
                // Not a change of the description: the listing keeps its moderation status.
                room.setEventProtection(enabled);
                roomRepository.save(room);
                if (protectionLogRepository != null) {
                    com.armastay.entity.RoomProtectionLog entry = new com.armastay.entity.RoomProtectionLog();
                    entry.setRoomId(room.getId());
                    entry.setEnabled(enabled);
                    entry.setChangedBy(landlord.getId());
                    entry.setChangedAt(java.time.LocalDateTime.now());
                    protectionLogRepository.save(entry);
                }
            }
            Response response = new Response();
            response.setStatusCode(200);
            response.setMessage("successful");
            response.setRoom(Utils.mapRoomEntityToRoomDTO(room));
            return response;
        } catch (OurException e) {
            return error(e);
        }
    }

    private Room requireOwnedRoom(User landlord, Long roomId) {
        return roomRepository.findByIdAndOwnerIdWithImages(roomId, landlord.getId())
                .orElseThrow(() -> new OurException("Room Not Found"));
    }

    private RoomImage findImage(Room room, Long imageId) {
        return room.getImages().stream()
                .filter(image -> image.getId() != null && image.getId().equals(imageId))
                .findFirst()
                .orElseThrow(() -> new OurException("Image Not Found"));
    }

    private void addUploadedImage(Room room, MultipartFile photo, int displayOrder, boolean primary) {
        validatePhoto(photo);
        CloudinaryUploadResult uploaded = cloudinaryService.uploadImageDetailed(photo);
        if (uploaded.url() == null || uploaded.url().isBlank()) {
            throw new OurException("Failed to upload photo");
        }
        if (primary) {
            room.getImages().forEach(image -> image.setPrimary(false));
        }
        RoomImage image = new RoomImage();
        image.setUrl(uploaded.url());
        image.setCloudinaryPublicId(uploaded.publicId());
        image.setDisplayOrder(displayOrder);
        image.setPrimary(primary);
        room.addImage(image);
        if (primary) {
            room.setRoomPhotoUrl(uploaded.url());
        }
    }

    private List<MultipartFile> nonEmptyPhotos(MultipartFile[] photos) {
        if (photos == null) {
            return List.of();
        }
        return Arrays.stream(photos)
                .filter(photo -> photo != null && !photo.isEmpty())
                .toList();
    }

    private void validatePhoto(MultipartFile photo) {
        ImageFiles.requireImage(photo);
    }

    private void requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new OurException(message);
        }
    }

    private PropertyKind parsePropertyKind(String value) {
        try {
            return PropertyKind.fromParam(value);
        } catch (IllegalArgumentException exception) {
            throw new OurException(exception.getMessage());
        }
    }

    private Response error(OurException exception) {
        Response response = new Response();
        String message = exception.getMessage();
        response.setStatusCode("Room Not Found".equals(message)
                || "Image Not Found".equals(message)
                || "Closed dates not found".equals(message) ? 404 : 400);
        response.setMessage(message);
        return response;
    }

    private Response serverError(String message) {
        Response response = new Response();
        response.setStatusCode(500);
        response.setMessage(message);
        return response;
    }
}
