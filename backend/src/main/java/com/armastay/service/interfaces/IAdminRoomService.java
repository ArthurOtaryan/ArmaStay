package com.armastay.service.interfaces;

import com.armastay.dto.Response;

public interface IAdminRoomService {

    Response getPendingRooms();

    Response getRooms(String status);

    Response getRoom(Long roomId);

    Response getCalendar(Long roomId, Integer year, Integer month);

    Response approveRoom(Long roomId);

    Response rejectRoom(Long roomId, String moderationNote);

    Response deleteRoom(Long roomId);
}
