package com.armastay.ai.client;

import lombok.Data;

import java.util.List;

@Data
public class LlmChatResponse {

    private List<LlmChatChoice> choices;
    private LlmChatError error;
}
