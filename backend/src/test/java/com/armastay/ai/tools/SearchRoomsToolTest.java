package com.armastay.ai.tools;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.ai.client.AiToolNames;
import com.armastay.dto.Response;
import com.armastay.dto.RoomDTO;
import com.armastay.dto.RoomSearchCriteria;
import com.armastay.exception.OurException;
import com.armastay.service.interfaces.IRoomService;
import com.armastay.service.search.RoomSearchValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SearchRoomsToolTest {

    @Mock
    private IRoomService roomService;

    @Mock
    private RoomSearchCriteriaMapper roomSearchCriteriaMapper;

    @Mock
    private RoomSearchValidator roomSearchValidator;

    @InjectMocks
    private SearchRoomsTool searchRoomsTool;

    @BeforeEach
    void setUp() {
        when(roomSearchCriteriaMapper.mapOurException(any(), any(OurException.class)))
                .thenAnswer(invocation -> AiToolResult.failure(
                        invocation.getArgument(0),
                        invocation.getArgument(1, OurException.class).getMessage(),
                        "VALIDATION_ERROR"));
    }

    @Test
    void execute_returnsCompactRoomSummaries() {
        RoomSearchCriteria criteria = new RoomSearchCriteria();
        criteria.setCity("Yerevan");

        RoomDTO roomDTO = new RoomDTO();
        roomDTO.setId(1L);
        roomDTO.setCity("Yerevan");
        roomDTO.setRoomType("Deluxe");
        roomDTO.setRoomPrice(new BigDecimal("150"));

        AiRoomSummary summary = new AiRoomSummary();
        summary.setId(1L);
        summary.setCity("Yerevan");

        Response response = new Response();
        response.setStatusCode(200);
        response.setRoomList(List.of(roomDTO));

        when(roomSearchCriteriaMapper.fromArguments(any())).thenReturn(criteria);
        when(roomSearchValidator.validateAndNormalize(criteria)).thenReturn(criteria);
        when(roomService.searchRooms(criteria)).thenReturn(response);
        when(roomSearchCriteriaMapper.toSummary(roomDTO)).thenReturn(summary);

        AiToolResult result = searchRoomsTool.execute(Map.of("city", "Yerevan"));

        assertTrue(result.isSuccess());
        assertEquals(AiToolNames.SEARCH_ROOMS, result.getToolName());
        assertNotNull(result.getData());
    }

    @Test
    void execute_mapsValidationErrors() {
        RoomSearchCriteria criteria = new RoomSearchCriteria();
        when(roomSearchCriteriaMapper.fromArguments(any())).thenReturn(criteria);
        when(roomSearchValidator.validateAndNormalize(criteria))
                .thenThrow(new OurException("Invalid city"));

        AiToolResult result = searchRoomsTool.execute(Map.of("city", "Unknown"));

        assertFalse(result.isSuccess());
        assertEquals("Invalid city", result.getMessage());
    }
}
