package com.armastay.ai.client;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
public class LlmChatChoice {

    private LlmMessage message;

    @JsonProperty("finish_reason")
    private String finishReason;
}
