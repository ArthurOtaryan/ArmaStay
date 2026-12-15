package com.armastay.ai.tools;

import com.armastay.ai.client.AiToolNames;
import com.armastay.dto.Response;
import com.armastay.dto.RoomDTO;
import com.armastay.exception.OurException;
import com.armastay.service.interfaces.IRoomService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class GetRoomByIdTool implements AiTool {

    @Autowired
    private IRoomService roomService;

    @Autowired
    private RoomSearchCriteriaMapper roomSearchCriteriaMapper;

    /** Optional: the traffic light is added only when the call gives stay dates. */
    @Autowired(required = false)
    private com.armastay.service.interfaces.IPriceFairnessService priceFairnessService;

    @Override
    public String getName() {
        return AiToolNames.GET_ROOM_BY_ID;
    }

    @Override
    public AiToolResult execute(Map<String, Object> arguments) {
        try {
            Long roomId = roomSearchCriteriaMapper.readRoomId(arguments);
            Response response = roomService.getRoomById(roomId);

            if (response.getStatusCode() == 404) {
                return AiToolResult.failure(getName(), "Room not found", "NOT_FOUND");
            }
            if (response.getStatusCode() != 200) {
                return AiToolResult.failure(getName(), response.getMessage(), "SERVICE_ERROR");
            }

            RoomDTO room = response.getRoom();
            room.setBookings(null);

            java.time.LocalDate checkIn = roomSearchCriteriaMapper.readOptionalDate(arguments, "checkInDate");
            java.time.LocalDate checkOut = roomSearchCriteriaMapper.readOptionalDate(arguments, "checkOutDate");
            AiRoomSummary summary = roomSearchCriteriaMapper.toSummary(room, checkIn, checkOut);
            if (priceFairnessService != null && checkIn != null && checkOut != null) {
                try {
                    summary.setPriceFairness(priceFairnessService.batch(java.util.List.of(roomId), checkIn, checkOut,
                            roomSearchCriteriaMapper.readOptionalInteger(arguments, "adults")).get(roomId));
                } catch (RuntimeException ignored) {
                    // bad or past dates: the room details are still returned
                }
            }
            return AiToolResult.success(getName(), "successful", summary);
        } catch (AiToolValidationException exception) {
            return AiToolResult.failure(getName(), exception.getMessage());
        } catch (OurException exception) {
            return roomSearchCriteriaMapper.mapOurException(getName(), exception);
        } catch (Exception exception) {
            return AiToolResult.failure(getName(), "Failed to get room by id", "SERVICE_ERROR");
        }
    }
}
