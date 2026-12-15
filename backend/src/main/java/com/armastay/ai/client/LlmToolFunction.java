package com.armastay.ai.client;

import lombok.Data;

import java.util.Map;

@Data
public class LlmToolFunction {

    private String name;
    private String description;
    private Map<String, Object> parameters;
}
