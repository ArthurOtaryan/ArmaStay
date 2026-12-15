package com.armastay.service.implementations;

import com.armastay.dto.HotelDTO;
import com.armastay.dto.Response;
import com.armastay.dto.RoomDTO;
import com.armastay.entity.Hotel;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.exception.OurException;
import com.armastay.repository.HotelRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.service.interfaces.IHotelService;
import com.armastay.utils.Utils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class HotelService implements IHotelService {

    private final HotelRepository hotelRepository;
    private final RoomRepository roomRepository;

    public HotelService(HotelRepository hotelRepository, RoomRepository roomRepository) {
        this.hotelRepository = hotelRepository;
        this.roomRepository = roomRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Response listHotels() {
        Response response = new Response();
        List<HotelDTO> hotels = hotelRepository.findAllByOrderByNameAsc().stream()
                .map(this::toDto)
                .toList();
        response.setStatusCode(200);
        response.setMessage("successful");
        response.setHotelList(hotels);
        return response;
    }

    @Override
    @Transactional
    public Response createHotel(HotelDTO request) {
        Response response = new Response();
        try {
            if (request == null || request.getName() == null || request.getName().isBlank()) {
                throw new OurException("Hotel name is required");
            }
            if (request.getCity() == null || request.getCity().isBlank()) {
                throw new OurException("Hotel city is required");
            }
            String name = request.getName().trim();
            String city = request.getCity().trim();
            Hotel hotel = hotelRepository.findByNameAndCity(name, city)
                    .orElseGet(Hotel::new);
            hotel.setName(name);
            hotel.setCity(city);
            hotel.setAddress(blankToNull(request.getAddress()));
            hotel.setLatitude(request.getLatitude());
            hotel.setLongitude(request.getLongitude());
            Hotel saved = hotelRepository.save(hotel);
            response.setStatusCode(200);
            response.setMessage("successful");
            response.setHotel(toDto(saved));
        } catch (OurException exception) {
            response.setStatusCode(400);
            response.setMessage(exception.getMessage());
        }
        return response;
    }

    @Override
    @Transactional(readOnly = true)
    public Response getHotel(Long hotelId) {
        Response response = new Response();
        try {
            Hotel hotel = hotelRepository.findById(hotelId)
                    .orElseThrow(() -> new OurException("Hotel Not Found"));
            HotelDTO dto = toDto(hotel);
            List<RoomDTO> rooms = roomRepository.findByHotelIdOrderByIdAsc(hotelId).stream()
                    .map(Utils::mapRoomEntityToRoomDTO)
                    .toList();
            dto.setRooms(rooms);
            dto.setRoomCount(rooms.size());
            response.setStatusCode(200);
            response.setMessage("successful");
            response.setHotel(dto);
            response.setRoomList(rooms);
        } catch (OurException exception) {
            response.setStatusCode(404);
            response.setMessage(exception.getMessage());
        }
        return response;
    }

    @Override
    @Transactional
    public void attachToRoom(Room room, Long hotelId, String hotelName) {
        PropertyKind kind = room.getPropertyKind() == null ? PropertyKind.HOTEL : room.getPropertyKind();
        if (kind == PropertyKind.HOUSE) {
            room.setHotel(null);
            return;
        }
        Hotel hotel;
        if (hotelId != null) {
            hotel = hotelRepository.findById(hotelId)
                    .orElseThrow(() -> new OurException("Hotel Not Found"));
        } else if (hotelName != null && !hotelName.isBlank() && room.getCity() != null && !room.getCity().isBlank()) {
            hotel = findOrCreate(hotelName.trim(), room.getCity().trim(), room.getAddress(),
                    room.getLatitude(), room.getLongitude());
        } else {
            throw new OurException("Pick or create a hotel before adding a hotel room");
        }
        room.setHotel(hotel);
        room.setHotelName(hotel.getName());
        if ((room.getCity() == null || room.getCity().isBlank()) && hotel.getCity() != null) {
            room.setCity(hotel.getCity());
        }
    }

    public Hotel findOrCreate(String name, String city, String address, Double latitude, Double longitude) {
        return hotelRepository.findByNameAndCity(name, city).orElseGet(() -> {
            Hotel hotel = new Hotel();
            hotel.setName(name);
            hotel.setCity(city);
            hotel.setAddress(blankToNull(address));
            hotel.setLatitude(latitude);
            hotel.setLongitude(longitude);
            return hotelRepository.save(hotel);
        });
    }

    private HotelDTO toDto(Hotel hotel) {
        HotelDTO dto = new HotelDTO();
        dto.setId(hotel.getId());
        dto.setName(hotel.getName());
        dto.setCity(hotel.getCity());
        dto.setAddress(hotel.getAddress());
        dto.setLatitude(hotel.getLatitude());
        dto.setLongitude(hotel.getLongitude());
        long count = hotel.getId() == null ? 0 : roomRepository.countByHotelId(hotel.getId());
        dto.setRoomCount((int) count);
        return dto;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public List<RoomDTO> siblingRooms(Room room) {
        if (room.getHotel() == null || room.getHotel().getId() == null) {
            return List.of();
        }
        return roomRepository.findByHotelIdAndModerationStatusAndIdNot(
                        room.getHotel().getId(),
                        RoomModerationStatus.APPROVED,
                        room.getId()
                ).stream()
                .map(Utils::mapSiblingRoom)
                .toList();
    }
}
