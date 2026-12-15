package com.armastay.ai.tools;

import com.armastay.ai.client.AiToolNames;
import com.armastay.dto.Response;
import com.armastay.dto.RoomDTO;
import com.armastay.dto.RoomSearchCriteria;
import com.armastay.exception.OurException;
import com.armastay.service.interfaces.IRoomService;
import com.armastay.service.search.RoomSearchValidator;
import com.armastay.service.search.RoomSearchResultValidator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class SearchRoomsTool implements AiTool {

    @Autowired
    private IRoomService roomService;

    @Autowired
    private RoomSearchCriteriaMapper roomSearchCriteriaMapper;

    @Autowired
    private RoomSearchValidator roomSearchValidator;

    @Autowired
    private RoomSearchResultValidator roomSearchResultValidator;

    @Autowired
    private NearbyRoomFallbackService nearbyRoomFallbackService;

    /** Optional: without it the answer simply carries no evidence. */
    @Autowired(required = false)
    private ConciergeEvidenceService conciergeEvidence;

    @Override
    public String getName() {
        return AiToolNames.SEARCH_ROOMS;
    }

    @Override
    public AiToolResult execute(Map<String, Object> arguments) {
        try {
            RoomSearchCriteria criteria = roomSearchCriteriaMapper.fromArguments(arguments);
            RoomSearchCriteria validated = roomSearchValidator.validateAndNormalize(criteria);
            Response response = roomService.searchRooms(validated);

            if (response.getStatusCode() != 200) {
                return AiToolResult.failure(getName(), response.getMessage(), "SERVICE_ERROR");
            }

            boolean empty = response.getTotalCount() != null && response.getTotalCount() == 0;
            boolean locationHasObjects = empty && nearbyRoomFallbackService.hasObjectsInRequestedLocation(validated);
            NearbyRoomFallbackService.Origin origin = null;
            // A checked condition that leaves nothing is named before the search moves to other towns (CON-3).
            java.util.Optional<ConciergeEvidenceService.Relaxation> relaxation = empty && conciergeEvidence != null
                    ? conciergeEvidence.relaxation(validated) : java.util.Optional.empty();
            if (empty && relaxation.isEmpty() && !validated.isStrictLocation()) {
                origin = nearbyRoomFallbackService.origin(validated).orElse(null);
                if (origin != null) {
                    RoomSearchCriteria fallback = nearbyRoomFallbackService.forOrigin(validated, origin);
                    response = roomService.searchRooms(fallback);
                    validated = roomSearchValidator.validateAndNormalize(fallback);
                }
            }

            List<RoomDTO> validatedRooms = roomSearchResultValidator == null
                    ? response.getRoomList()
                    : roomSearchResultValidator.validate(response.getRoomList(), validated);
            List<AiRoomSummary> rooms = mapRooms(validatedRooms, validated);
            Map<String, Object> data = new HashMap<>();
            data.put("rooms", rooms);
            data.put("count", rooms.size());
            relaxation.ifPresent(option -> data.put("relaxation", option));
            if (conciergeEvidence != null) {
                conciergeEvidence.decorate(rooms, data, validated);
            }
            if (response.getTotalCount() != null) {
                data.put("totalCount", response.getTotalCount());
            }
            if (validated.getMaxRoomPrice() != null) {
                data.put("appliedMaxRoomPrice", validated.getMaxRoomPrice());
            }
            if (validated.getTotalBudget() != null) {
                data.put("totalBudget", validated.getTotalBudget());
            }
            if (validated.getNearCity() != null) {
                data.put("nearCity", validated.getNearCity());
                data.put("radiusKm", validated.getRadiusKm());
            }
            if (origin != null) {
                data.put("fallbackSearch", true);
                data.put("fallbackOrigin", origin.name());
                data.put("fallbackRadiusKm", NearbyRoomFallbackService.DEFAULT_RADIUS_KM);
                data.put("requestedLocation", criteria.getCity() != null ? criteria.getCity()
                        : criteria.getMarz() != null ? criteria.getMarz() : criteria.getStayTag());
            } else if (locationHasObjects) {
                data.put("locationHasObjects", true);
                data.put("requestedLocation", criteria.getCity() != null ? criteria.getCity()
                        : criteria.getMarz() != null ? criteria.getMarz() : criteria.getStayTag());
            }

            return AiToolResult.success(getName(), "successful", data);
        } catch (AiToolValidationException exception) {
            return AiToolResult.failure(getName(), exception.getMessage());
        } catch (OurException exception) {
            return roomSearchCriteriaMapper.mapOurException(getName(), exception);
        } catch (Exception exception) {
            return AiToolResult.failure(getName(), "Failed to search rooms", "SERVICE_ERROR");
        }
    }

    private List<AiRoomSummary> mapRooms(List<RoomDTO> roomList, RoomSearchCriteria criteria) {
        if (roomList == null) {
            return List.of();
        }
        return roomList.stream()
                .map(room -> roomSearchCriteriaMapper.toSummary(
                        room, criteria.getCheckInDate(), criteria.getCheckOutDate()))
                .toList();
    }
}
