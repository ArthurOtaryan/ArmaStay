package com.armastay.ai.tools;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.config.ChatMdcKeys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class AiToolExecutor {

    private static final Logger log = LoggerFactory.getLogger(AiToolExecutor.class);

    private final AiToolRegistry aiToolRegistry;
    private final AiToolArgumentParser aiToolArgumentParser;
    private final ObjectMapper objectMapper;

    public AiToolExecutor(
            AiToolRegistry aiToolRegistry,
            AiToolArgumentParser aiToolArgumentParser,
            ObjectMapper objectMapper
    ) {
        this.aiToolRegistry = aiToolRegistry;
        this.aiToolArgumentParser = aiToolArgumentParser;
        this.objectMapper = objectMapper;
    }

    public AiToolResult execute(String toolName, String argumentsJson) {
        long startedAt = System.currentTimeMillis();

        if (toolName == null || toolName.isBlank()) {
            return AiToolResult.failure("unknown", "Tool name is required", "FORBIDDEN_TOOL");
        }

        if (!aiToolRegistry.isAllowed(toolName)) {
            log.warn("Rejected disallowed tool call: requestId={}, toolName={}, success=false",
                    MDC.get(ChatMdcKeys.REQUEST_ID), toolName);
            return AiToolResult.failure(toolName, "Tool is not allowed", "FORBIDDEN_TOOL");
        }

        try {
            MDC.put(ChatMdcKeys.TOOL_NAME, toolName);

            Map<String, Object> arguments = aiToolArgumentParser.parseArguments(argumentsJson);
            AiTool tool = aiToolRegistry.getTool(toolName);
            AiToolResult result = tool.execute(arguments);

            long durationMs = System.currentTimeMillis() - startedAt;
            log.info("Tool execution finished: requestId={}, userId={}, conversationId={}, toolName={}, success={}, durationMs={}",
                    MDC.get(ChatMdcKeys.REQUEST_ID),
                    MDC.get(ChatMdcKeys.USER_ID),
                    MDC.get(ChatMdcKeys.CONVERSATION_ID),
                    toolName,
                    result.isSuccess(),
                    durationMs);

            return result;
        } catch (AiToolValidationException exception) {
            log.warn("Tool argument validation failed: requestId={}, toolName={}, reason={}, success=false",
                    MDC.get(ChatMdcKeys.REQUEST_ID), toolName, exception.getMessage());
            return AiToolResult.failure(toolName, exception.getMessage());
        } catch (Exception exception) {
            log.error("Tool execution failed: requestId={}, toolName={}, error={}, success=false",
                    MDC.get(ChatMdcKeys.REQUEST_ID), toolName, exception.getMessage());
            return AiToolResult.failure(toolName, "Tool execution failed", "SERVICE_ERROR");
        } finally {
            MDC.remove(ChatMdcKeys.TOOL_NAME);
        }
    }

    public String executeAsJson(String toolName, String argumentsJson) {
        AiToolResult result = execute(toolName, argumentsJson);
        try {
            return objectMapper.writeValueAsString(result);
        } catch (Exception exception) {
            return "{\"success\":false,\"message\":\"Failed to serialize tool result\"}";
        }
    }
}
