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
public class SearchAvailableRoomsTool implements AiTool {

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

    /** Optional: without it (or when the check fails) results simply carry no traffic light. */
    @Autowired(required = false)
    private com.armastay.service.interfaces.IPriceFairnessService priceFairnessService;

    /** One batch call for the whole page of results; a failure never breaks the search answer. */
    private void addPriceFairness(List<AiRoomSummary> rooms, RoomSearchCriteria criteria) {
        if (priceFairnessService == null || rooms.isEmpty()) {
            return;
        }
        try {
            List<Long> ids = rooms.stream().map(AiRoomSummary::getId).filter(java.util.Objects::nonNull)
                    .limit(com.armastay.pricing.PriceFairnessService.MAX_BATCH).toList();
            Map<Long, com.armastay.pricing.PriceFairnessService.Light> lights = priceFairnessService.batch(
                    ids, criteria.getCheckInDate(), criteria.getCheckOutDate(), criteria.getMinMaxAdults());
            rooms.forEach(room -> room.setPriceFairness(lights.get(room.getId())));
        } catch (RuntimeException ignored) {
            // e.g. dates the check does not accept: the rooms are still shown, without a colour
        }
    }

    /** Optional: without it the answer simply carries no evidence. */
    @Autowired(required = false)
    private ConciergeEvidenceService conciergeEvidence;

    @Override
    public String getName() {
        return AiToolNames.SEARCH_AVAILABLE_ROOMS;
    }

    @Override
    public AiToolResult execute(Map<String, Object> arguments) {
        try {
            RoomSearchCriteria criteria = roomSearchCriteriaMapper.fromArguments(arguments);
            if (criteria.getCheckInDate() == null || criteria.getCheckOutDate() == null) {
                return AiToolResult.failure(getName(), "checkInDate and checkOutDate are required");
            }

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
                    ? (response.getRoomList() == null ? List.of() : response.getRoomList())
                    : roomSearchResultValidator.validate(response.getRoomList(), validated);
            RoomSearchCriteria resultCriteria = validated;
            List<AiRoomSummary> rooms = validatedRooms.stream()
                    .map(room -> roomSearchCriteriaMapper.toSummary(
                            room, resultCriteria.getCheckInDate(), resultCriteria.getCheckOutDate()))
                    .toList();

            addPriceFairness(rooms, resultCriteria);
            if (resultCriteria.getNearEventId() != null) {
                // Opening a room from an event search keeps the event, so the booking can be linked to it (EVP-2).
                rooms.forEach(room -> {
                    if (room.getPagePath() != null && !room.getPagePath().contains("?")) {
                        room.setPagePath(room.getPagePath() + "?event=" + resultCriteria.getNearEventId());
                    }
                });
            }

            Map<String, Object> data = new HashMap<>();
            data.put("rooms", rooms);
            data.put("count", rooms.size());
            relaxation.ifPresent(option -> data.put("relaxation", option));
            if (conciergeEvidence != null) {
                conciergeEvidence.decorate(rooms, data, resultCriteria);
            }
            if (response.getTotalCount() != null) {
                data.put("totalCount", response.getTotalCount());
            }
            data.put("checkInDate", validated.getCheckInDate().toString());
            data.put("checkOutDate", validated.getCheckOutDate().toString());
            data.put("nights", com.armastay.ai.support.StayBudgetCalculator.nights(
                    validated.getCheckInDate(), validated.getCheckOutDate()));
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
            return AiToolResult.failure(getName(), "Failed to search available rooms", "SERVICE_ERROR");
        }
    }
}
