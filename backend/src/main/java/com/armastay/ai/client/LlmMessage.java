package com.armastay.ai.client;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.util.List;

@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class LlmMessage {

    private String role;
    private String content;
    private String name;

    @JsonProperty("tool_call_id")
    private String toolCallId;

    @JsonProperty("tool_calls")
    private List<LlmToolCall> toolCalls;

    public static LlmMessage system(String content) {
        LlmMessage message = new LlmMessage();
        message.setRole("system");
        message.setContent(content);
        return message;
    }

    public static LlmMessage user(String content) {
        LlmMessage message = new LlmMessage();
        message.setRole("user");
        message.setContent(content);
        return message;
    }

    public static LlmMessage assistant(String content) {
        LlmMessage message = new LlmMessage();
        message.setRole("assistant");
        message.setContent(content);
        return message;
    }

    public static LlmMessage assistantWithToolCalls(List<LlmToolCall> toolCalls) {
        LlmMessage message = new LlmMessage();
        message.setRole("assistant");
        message.setToolCalls(toolCalls);
        return message;
    }

    public static LlmMessage tool(String toolCallId, String content) {
        LlmMessage message = new LlmMessage();
        message.setRole("tool");
        message.setToolCallId(toolCallId);
        message.setContent(content);
        return message;
    }
}
