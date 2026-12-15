package com.armastay.ai.tools;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.ai.client.AiToolNames;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AiToolExecutorTest {

    @Mock
    private AiTool searchRoomsTool;

    private AiToolExecutor aiToolExecutor;

    @BeforeEach
    void setUp() {
        when(searchRoomsTool.getName()).thenReturn(AiToolNames.SEARCH_ROOMS);
        when(searchRoomsTool.execute(any())).thenReturn(
                AiToolResult.success(AiToolNames.SEARCH_ROOMS, "successful", Map.of("count", 0)));

        AiToolRegistry registry = new AiToolRegistry(List.of(searchRoomsTool));
        AiToolArgumentParser parser = new AiToolArgumentParser(new ObjectMapper());
        aiToolExecutor = new AiToolExecutor(registry, parser, new ObjectMapper());
    }

    @Test
    void execute_rejectsDisallowedTool() {
        AiToolResult result = aiToolExecutor.execute("delete_all_users", "{}");

        assertFalse(result.isSuccess());
        assertEquals("FORBIDDEN_TOOL", result.getErrorCode());
    }

    @Test
    void execute_runsAllowedTool() {
        AiToolResult result = aiToolExecutor.execute(AiToolNames.SEARCH_ROOMS, "{\"city\":\"Yerevan\"}");

        assertTrue(result.isSuccess());
        assertEquals(AiToolNames.SEARCH_ROOMS, result.getToolName());
    }

    @Test
    void execute_rejectsForbiddenToolNames() {
        for (String toolName : List.of("execute_sql", "query_database", "drop_table", "get_other_user_data")) {
            AiToolResult result = aiToolExecutor.execute(toolName, "{}");
            assertFalse(result.isSuccess());
            assertEquals("FORBIDDEN_TOOL", result.getErrorCode());
            assertEquals(toolName, result.getToolName());
        }
    }

    @Test
    void execute_rejectsBlankToolName() {
        AiToolResult result = aiToolExecutor.execute("  ", "{}");

        assertFalse(result.isSuccess());
        assertEquals("FORBIDDEN_TOOL", result.getErrorCode());
    }
}
