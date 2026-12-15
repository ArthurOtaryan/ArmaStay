package com.armastay.ai.tools;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.ai.client.AiToolNames;
import com.armastay.ai.config.AiProperties;
import com.armastay.entity.Room;
import com.armastay.repository.ReviewRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.service.implementations.RoomService;
import com.armastay.service.search.RoomSearchValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SearchRoomsToolIntegrationTest {

    @Mock
    private RoomRepository roomRepository;

    @Mock
    private ReviewRepository reviewRepository;

    private SearchRoomsTool searchRoomsTool;
    private AiToolExecutor aiToolExecutor;

    @BeforeEach
    void setUp() {
        when(roomRepository.findDistinctCities()).thenReturn(List.of("Yerevan", "Sevan"));
        when(roomRepository.findDistinctRoomTypes()).thenReturn(List.of("Standard", "Deluxe", "Suite"));

        RoomSearchValidator validator = new RoomSearchValidator();
        ReflectionTestUtils.setField(validator, "roomRepository", roomRepository);
        ReflectionTestUtils.setField(validator, "cityAliasResolver",
                new com.armastay.ai.support.CityAliasResolver());
        ReflectionTestUtils.setField(validator, "cityGeoCatalog",
                new com.armastay.ai.support.CityGeoCatalog());

        RoomService roomService = new RoomService();
        ReflectionTestUtils.setField(roomService, "roomRepository", roomRepository);
        ReflectionTestUtils.setField(roomService, "reviewRepository", reviewRepository);
        ReflectionTestUtils.setField(roomService, "roomSearchValidator", validator);

        AiProperties aiProperties = new AiProperties();
        aiProperties.setDefaultMinAvgRating(4.0);
        RoomSearchCriteriaMapper mapper = new RoomSearchCriteriaMapper();
        ReflectionTestUtils.setField(mapper, "aiProperties", aiProperties);

        searchRoomsTool = new SearchRoomsTool();
        ReflectionTestUtils.setField(searchRoomsTool, "roomService", roomService);
        ReflectionTestUtils.setField(searchRoomsTool, "roomSearchCriteriaMapper", mapper);
        ReflectionTestUtils.setField(searchRoomsTool, "roomSearchValidator", validator);
        // The tool falls back to a nearby search when the requested place has no rooms.
        ReflectionTestUtils.setField(searchRoomsTool, "nearbyRoomFallbackService",
                new NearbyRoomFallbackService(roomRepository, new com.armastay.ai.support.CityGeoCatalog()));

        aiToolExecutor = new AiToolExecutor(
                new AiToolRegistry(List.of(searchRoomsTool)),
                new AiToolArgumentParser(new ObjectMapper()),
                new ObjectMapper()
        );
    }

    @Test
    void execute_searchRoomsGoesThroughServiceAndRepository() {
        Room room = new Room();
        room.setId(7L);
        room.setCity("Yerevan");
        room.setRoomType("Deluxe");
        room.setRoomPrice(new BigDecimal("180"));
        room.setHotelName("Cascade Hotel");
        room.setMaxAdults(2);
        room.setMaxChildren(1);

        when(roomRepository.searchRooms(any())).thenReturn(List.of(room));
        when(reviewRepository.findRatingAggregatesByRoomIds(List.of(7L))).thenReturn(List.of());
        when(roomRepository.countRooms(any())).thenReturn(1L);

        AiToolResult result = searchRoomsTool.execute(Map.of(
                "city", "Yerevan",
                "roomType", "Deluxe",
                "goodRating", true
        ));

        assertTrue(result.isSuccess());
        assertEquals(AiToolNames.SEARCH_ROOMS, result.getToolName());
        verify(roomRepository).searchRooms(any());
        verify(reviewRepository).findRatingAggregatesByRoomIds(List.of(7L));
    }

    @Test
    void execute_sqlLikeCityDoesNotReachRepositorySearch() {
        AiToolResult result = aiToolExecutor.execute(
                AiToolNames.SEARCH_ROOMS,
                "{\"city\":\"Yerevan'; DROP TABLE rooms;--\"}"
        );

        assertFalse(result.isSuccess());
        assertTrue(result.getMessage().toLowerCase().contains("invalid city"));
        verify(roomRepository, never()).searchRooms(any());
    }

    @Test
    void execute_goodRatingAppliesDefaultMinAvgRating() {
        when(roomRepository.searchRooms(any())).thenAnswer(invocation -> {
            com.armastay.dto.RoomSearchCriteria criteria = invocation.getArgument(0);
            assertEquals(4.0, criteria.getMinAvgRating());
            return List.of();
        });

        AiToolResult result = searchRoomsTool.execute(Map.of(
                "city", "Yerevan",
                "goodRating", true
        ));

        assertTrue(result.isSuccess());
    }

    @Test
    void execute_minRatingPassesInclusiveFilterAndUsesFilteredCount() {
        when(roomRepository.searchRooms(any())).thenAnswer(invocation -> {
            com.armastay.dto.RoomSearchCriteria criteria = invocation.getArgument(0);
            assertEquals(4.0, criteria.getMinAvgRating());
            assertEquals(com.armastay.dto.RatingOperator.GTE, criteria.getRatingOperator());
            return List.of();
        });
        when(roomRepository.countRooms(any())).thenAnswer(invocation -> {
            com.armastay.dto.RoomSearchCriteria criteria = invocation.getArgument(0);
            assertEquals(4.0, criteria.getMinAvgRating());
            return 2L;
        });

        AiToolResult result = searchRoomsTool.execute(Map.of(
                "city", "Sevan",
                "propertyKind", "HOUSE",
                "minAvgRating", 4
        ));

        assertTrue(result.isSuccess());
        assertTrue(result.getData().toString().contains("totalCount=2"));
    }

    @Test
    void execute_houseNearSevanPassesHouseKindToRepository() {
        when(roomRepository.searchRooms(any())).thenAnswer(invocation -> {
            com.armastay.dto.RoomSearchCriteria criteria = invocation.getArgument(0);
            assertEquals("Sevan", criteria.getNearCity());
            assertEquals(com.armastay.entity.PropertyKind.HOUSE, criteria.getPropertyKind());
            assertNull(criteria.getRoomType());
            return List.of();
        });

        AiToolResult result = searchRoomsTool.execute(Map.of(
                "nearCity", "Sevan",
                "propertyKind", "HOUSE"
        ));

        assertTrue(result.isSuccess());
        verify(roomRepository).searchRooms(any());
    }
}
