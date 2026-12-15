package com.armastay.ai.client;

import lombok.Data;

@Data
public class LlmToolCallFunction {

    private String name;
    private String arguments;
}
