package com.armastay.ai.tools;

import com.armastay.ai.client.AiToolNames;
import com.armastay.ai.client.LlmToolDefinition;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class AiToolSchemaProviderTest {

    private final AiToolSchemaProvider provider = new AiToolSchemaProvider();

    @Test
    void getToolDefinitions_containsAllApprovedTools() {
        List<LlmToolDefinition> tools = provider.getToolDefinitions();

        Set<String> toolNames = tools.stream()
                .map(tool -> tool.getFunction().getName())
                .collect(Collectors.toSet());

        assertEquals(9, tools.size());
        assertTrue(toolNames.contains(AiToolNames.SEARCH_ROOMS));
        assertTrue(toolNames.contains(AiToolNames.GET_ROOM_BY_ID));
        assertTrue(toolNames.contains(AiToolNames.LIST_ROOM_TYPES));
        assertTrue(toolNames.contains(AiToolNames.LIST_CITIES));
        assertTrue(toolNames.contains(AiToolNames.SEARCH_AVAILABLE_ROOMS));
        assertTrue(toolNames.contains(AiToolNames.SEARCH_EVENTS));
        assertTrue(toolNames.contains(AiToolNames.GET_ROOM_REVIEWS));
        assertTrue(toolNames.contains(AiToolNames.GET_LISTING_HONESTY));
        assertTrue(toolNames.contains(AiToolNames.LIST_MY_FAVORITES));
    }

    @Test
    void searchRoomsSchema_usesRealFieldNames() {
        LlmToolDefinition searchRooms = provider.getToolDefinitions().stream()
                .filter(tool -> AiToolNames.SEARCH_ROOMS.equals(tool.getFunction().getName()))
                .findFirst()
                .orElseThrow();

        Map<String, Object> properties = searchRooms.getFunction().getParameters();
        assertNotNull(properties.get("properties"));

        @SuppressWarnings("unchecked")
        Map<String, Object> propertyMap = (Map<String, Object>) properties.get("properties");
        assertTrue(propertyMap.containsKey("city"));
        assertTrue(propertyMap.containsKey("roomType"));
        assertTrue(propertyMap.containsKey("apartmentRooms"));
        assertTrue(propertyMap.containsKey("propertyKind"));
        assertTrue(propertyMap.containsKey("maxRoomPrice"));
        assertTrue(propertyMap.containsKey("minAvgRating"));
        assertTrue(compactProperties(AiToolNames.SEARCH_ROOMS).containsKey("minAvgRating"));
        assertTrue(compactProperties(AiToolNames.SEARCH_AVAILABLE_ROOMS).containsKey("minAvgRating"));
        assertTrue(compactProperties(AiToolNames.SEARCH_ROOMS).containsKey("goodRating"));
        assertTrue(propertyMap.containsKey("minMaxAdults"));
        assertPropertyKindEnum(propertyMap.get("propertyKind"));
    }

    @Test
    void searchTools_exposeHotelAndHousePropertyKindNotAsRoomType() {
        Map<String, Object> searchRooms = propertiesOf(AiToolNames.SEARCH_ROOMS);
        Map<String, Object> searchAvailable = propertiesOf(AiToolNames.SEARCH_AVAILABLE_ROOMS);

        assertPropertyKindEnum(searchRooms.get("propertyKind"));
        assertPropertyKindEnum(searchAvailable.get("propertyKind"));

        String searchRoomsRoomType = descriptionOf(searchRooms.get("roomType"));
        String searchAvailableRoomType = descriptionOf(searchAvailable.get("roomType"));
        assertTrue(searchRoomsRoomType.toLowerCase().contains("propertykind"));
        assertTrue(searchAvailableRoomType.toLowerCase().contains("house")
                || searchAvailableRoomType.contains("дом"));
        assertFalse(provider.getToolDefinitions().stream()
                .anyMatch(tool -> tool.getFunction().getName().toLowerCase().contains("book")));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> compactProperties(String toolName) {
        LlmToolDefinition tool = provider.getCompactToolDefinitions().stream()
                .filter(item -> toolName.equals(item.getFunction().getName()))
                .findFirst()
                .orElseThrow();
        return (Map<String, Object>) tool.getFunction().getParameters().get("properties");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> propertiesOf(String toolName) {
        LlmToolDefinition tool = provider.getToolDefinitions().stream()
                .filter(item -> toolName.equals(item.getFunction().getName()))
                .findFirst()
                .orElseThrow();
        Map<String, Object> parameters = tool.getFunction().getParameters();
        return (Map<String, Object>) parameters.get("properties");
    }

    @SuppressWarnings("unchecked")
    private void assertPropertyKindEnum(Object propertyKindSchema) {
        assertNotNull(propertyKindSchema);
        Map<String, Object> schema = (Map<String, Object>) propertyKindSchema;
        assertEquals(List.of("HOTEL", "HOUSE"), schema.get("enum"));
        String description = String.valueOf(schema.get("description"));
        assertTrue(description.contains("NOT roomType") || description.toLowerCase().contains("not roomtype"));
        assertTrue(description.contains("дом") || description.toLowerCase().contains("house"));
    }

    @SuppressWarnings("unchecked")
    private String descriptionOf(Object propertySchema) {
        return String.valueOf(((Map<String, Object>) propertySchema).get("description"));
    }
}
