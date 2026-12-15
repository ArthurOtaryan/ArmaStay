package com.armastay.service.interfaces;

import com.armastay.dto.Response;
import com.armastay.dto.RoomSearchCriteria;
import com.armastay.dto.StayRuleFields;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface IRoomService {

    Response addNewRoom(MultipartFile photo, String roomType, BigDecimal roomPrice, String description, 
                       String address, String city, Double latitude, Double longitude, int maxAdults, int maxChildren,
                       String hotelName, Long hotelId, Integer apartmentRooms, String propertyKind, StayRuleFields stayRules);

    List<String> getAllRoomTypes();

    Response getAllRooms();

    Response getAllRooms(Integer page, Integer size);

    Response deleteRoom(Long roomId);

    Response updateRoom(Long roomId, String description, String roomType, BigDecimal roomPrice, 
                       MultipartFile photo, String address, String city, Double latitude, Double longitude,
                       String hotelName, Long hotelId, Integer maxAdults, Integer maxChildren, Integer apartmentRooms,
                       String propertyKind, StayRuleFields stayRules);

    Response getRoomById(Long roomId);

    Response getAvailableRoomsByDataAndType(LocalDate checkInDate, LocalDate checkOutDate, String roomType);

    Response getAllAvailableRooms(LocalDate checkInDate, LocalDate checkOutDate);

    List<String> getAllCities();

    Response searchRooms(RoomSearchCriteria criteria);
}
