package com.armastay.service.interfaces;

import com.armastay.dto.HotelDTO;
import com.armastay.dto.Response;
import com.armastay.entity.Room;

public interface IHotelService {

    Response listHotels();

    Response createHotel(HotelDTO request);

    Response getHotel(Long hotelId);

    void attachToRoom(Room room, Long hotelId, String hotelName);
}
