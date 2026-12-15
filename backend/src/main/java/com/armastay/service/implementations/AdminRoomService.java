package com.armastay.service.implementations;

import com.armastay.booking.ListingOccupancy;
import com.armastay.booking.StayClosedDates;
import com.armastay.dto.ListingCalendarDTO;
import com.armastay.dto.Response;
import com.armastay.entity.Booking;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.Room;
import com.armastay.entity.RoomImage;
import com.armastay.entity.ModerationNotes;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.exception.OurException;
import com.armastay.repository.BookingRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.repository.StayBlockRepository;
import com.armastay.service.CloudinaryService;
import com.armastay.service.interfaces.IAdminRoomService;
import com.armastay.utils.Utils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

@Service
public class AdminRoomService implements IAdminRoomService {

    @Autowired
    private RoomRepository roomRepository;
    @Autowired
    private BookingRepository bookingRepository;
    @Autowired
    private StayBlockRepository stayBlockRepository;
    @Autowired
    private CloudinaryService cloudinaryService;
    // Starts the listing-honesty recompute after approval; a no-op publisher in hand-built tests.
    @Autowired(required = false)
    private org.springframework.context.ApplicationEventPublisher eventPublisher = event -> { };
    @Autowired(required = false)
    private com.armastay.service.interfaces.IAmenityService amenityService;

    @Override
    public Response getPendingRooms() {
        return listByStatus();
    }

    @Override
    public Response getRooms(String status) {
        Response response = new Response();
        try {
            List<Room> rooms;
            if (status == null || status.isBlank()) {
                rooms = roomRepository.findAllForModeration();
            } else {
                rooms = roomRepository.findForModerationByStatus(parseStatus(status));
            }
            response.setStatusCode(200);
            response.setMessage("successful");
            response.setRoomList(Utils.mapRoomListEntityToAdminRoomListDTO(rooms));
        } catch (OurException e) {
            return error(e);
        } catch (Exception e) {
            return serverError("Error retrieving rooms");
        }
        return response;
    }

    @Override
    @Transactional
    public Response getRoom(Long roomId) {
        Response response = new Response();
        try {
            Room room = requireRoom(roomId);
            response.setStatusCode(200);
            response.setMessage("successful");
            com.armastay.dto.RoomDTO dto = Utils.mapRoomEntityToAdminRoomDTO(room);
            if (amenityService != null) {
                // The moderation card shows exactly what changed in the amenities since the last approval.
                dto.setAmenities(amenityService.forRoom(room.getId()));
                dto.setAmenityChanges(amenityService.changesSinceApproval(room.getId(), "en"));
            }
            response.setRoom(dto);
        } catch (OurException e) {
            return error(e);
        } catch (Exception e) {
            return serverError("Error retrieving room");
        }
        return response;
    }

    @Override
    public Response getCalendar(Long roomId, Integer year, Integer month) {
        Response response = new Response();
        try {
            Room room = requireRoom(roomId);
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

    @Override
    @Transactional
    public Response approveRoom(Long roomId) {
        return setStatus(roomId, RoomModerationStatus.APPROVED, null);
    }

    @Override
    @Transactional
    public Response rejectRoom(Long roomId, String moderationNote) {
        return setStatus(roomId, RoomModerationStatus.REJECTED, moderationNote);
    }

    @Override
    @Transactional
    public Response deleteRoom(Long roomId) {
        Response response = new Response();
        try {
            Room room = requireRoom(roomId);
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
            return serverError("Error deleting room");
        }
        return response;
    }

    private Response listByStatus() {
        Response response = new Response();
        try {
            List<Room> rooms = roomRepository.findForModerationByStatus(RoomModerationStatus.PENDING);
            response.setStatusCode(200);
            response.setMessage("successful");
            response.setRoomList(Utils.mapRoomListEntityToAdminRoomListDTO(rooms));
        } catch (Exception e) {
            return serverError("Error retrieving rooms");
        }
        return response;
    }

    private Response setStatus(Long roomId, RoomModerationStatus status, String moderationNote) {
        Response response = new Response();
        try {
            Room room = requireRoom(roomId);
            if (status == RoomModerationStatus.REJECTED) {
                room.setModerationNote(ModerationNotes.requireRejectReason(moderationNote));
            } else {
                room.setModerationNote(null);
            }
            if (status == RoomModerationStatus.APPROVED && room.getApprovedAt() == null
                    && room.getModerationStatus() != RoomModerationStatus.APPROVED) {
                room.setApprovedAt(java.time.LocalDateTime.now());
            }
            room.setModerationStatus(status);
            Room saved = roomRepository.save(room);
            if (status == RoomModerationStatus.APPROVED) {
                if (amenityService != null) {
                    amenityService.snapshotApproved(saved.getId());
                }
                // Description or amenities may have changed: listing honesty re-reads them after the commit.
                eventPublisher.publishEvent(new com.armastay.honesty.ListingApprovedEvent(saved.getId()));
            }
            response.setStatusCode(200);
            response.setMessage("successful");
            response.setRoom(Utils.mapRoomEntityToAdminRoomDTO(saved));
        } catch (OurException e) {
            return error(e);
        } catch (Exception e) {
            return serverError("Error updating room status");
        }
        return response;
    }

    private Room requireRoom(Long roomId) {
        return roomRepository.findByIdWithImagesAndOwner(roomId)
                .orElseThrow(() -> new OurException("Room Not Found"));
    }

    private RoomModerationStatus parseStatus(String status) {
        try {
            return RoomModerationStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new OurException("Invalid status");
        }
    }

    private Response error(OurException exception) {
        Response response = new Response();
        response.setStatusCode("Room Not Found".equals(exception.getMessage()) ? 404 : 400);
        response.setMessage(exception.getMessage());
        return response;
    }

    private Response serverError(String message) {
        Response response = new Response();
        response.setStatusCode(500);
        response.setMessage(message);
        return response;
    }
}
