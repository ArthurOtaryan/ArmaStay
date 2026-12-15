package com.armastay.ai.tools;

import com.armastay.ai.client.AiToolNames;
import com.armastay.entity.Room;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.repository.RoomRepository;
import com.armastay.service.interfaces.IHonestyService;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Read-only chat tool (CON-3): the published honesty report of one approved listing — index, confirmed and disproved
 * promises with numbers and at most one quote each. Host drafts are never returned.
 */
@Component
public class GetListingHonestyTool implements AiTool {

    private final RoomRepository roomRepository;
    private final IHonestyService honestyService;

    public GetListingHonestyTool(RoomRepository roomRepository, IHonestyService honestyService) {
        this.roomRepository = roomRepository;
        this.honestyService = honestyService;
    }

    @Override
    public String getName() {
        return AiToolNames.GET_LISTING_HONESTY;
    }

    @Override
    public AiToolResult execute(Map<String, Object> arguments) {
        Long roomId;
        try {
            roomId = Long.valueOf(String.valueOf(arguments.get("roomId")).replaceAll("\\.0+$", "").trim());
        } catch (NumberFormatException exception) {
            return AiToolResult.failure(getName(), "roomId is required");
        }
        Optional<Room> room = roomRepository.findById(roomId)
                .filter(found -> found.getModerationStatus() == RoomModerationStatus.APPROVED);
        if (room.isEmpty()) {
            return AiToolResult.failure(getName(), "Room not found", "NOT_FOUND");
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("honestyRoomId", roomId);
        data.put("hotelName", room.get().getHotelName());
        Optional<Map<String, Object>> evidence = honestyService.publishedEvidence(roomId);
        data.put("published", evidence.isPresent());
        evidence.ifPresent(data::putAll);
        data.put("pagePath", RoomChatLinkAppender.pagePath(roomId));
        return AiToolResult.success(getName(), "successful", data);
    }
}
