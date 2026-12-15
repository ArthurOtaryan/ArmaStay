package com.armastay.ai.client;

import lombok.Data;

@Data
public class LlmToolCall {

    private String id;
    private String type;
    private LlmToolCallFunction function;
}
