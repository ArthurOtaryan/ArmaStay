package com.armastay.ai.client;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class LlmChatResult {

    private String assistantContent;
    private List<LlmToolCall> toolCalls = new ArrayList<>();
    private String finishReason;
    private boolean hasToolCalls;

    public static LlmChatResult fromAssistantMessage(String content, String finishReason) {
        LlmChatResult result = new LlmChatResult();
        result.setAssistantContent(content);
        result.setFinishReason(finishReason);
        result.setHasToolCalls(false);
        return result;
    }

    public static LlmChatResult fromToolCalls(List<LlmToolCall> toolCalls, String finishReason) {
        LlmChatResult result = new LlmChatResult();
        result.setToolCalls(toolCalls != null ? toolCalls : new ArrayList<>());
        result.setFinishReason(finishReason);
        result.setHasToolCalls(!result.getToolCalls().isEmpty());
        return result;
    }
}
