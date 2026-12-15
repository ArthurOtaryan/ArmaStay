package com.armastay.ai.client;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class LlmChatRequest {

    private String model;
    private List<LlmMessage> messages;
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    private List<LlmToolDefinition> tools;

    /** Sent only when tools are present. Gemini rejects tool_choice without tools. */
    @JsonProperty("tool_choice")
    private String toolChoice;

    @JsonProperty("max_tokens")
    private Integer maxTokens;

    private Double temperature;

    /** Gemini thinking budget. Omitted for local Ollama. */
    @JsonProperty("reasoning_effort")
    private String reasoningEffort;

    @JsonProperty("keep_alive")
    private String keepAlive;

    /** Omitted unless the answer call should stream tokens. */
    private Boolean stream;

    /** {"type":"json_schema",...} or {"type":"json_object"}; omitted for ordinary chat calls. */
    @JsonProperty("response_format")
    private Map<String, Object> responseFormat;
}
