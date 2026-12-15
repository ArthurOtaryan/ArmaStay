package com.armastay.ai.client;

import lombok.Data;

@Data
public class LlmChatError {

    private String message;
    private String type;
    private String code;
}
