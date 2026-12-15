package com.armastay.ai.client;

import lombok.Data;

import java.util.Map;

@Data
public class LlmToolDefinition {

    private String type = "function";
    private LlmToolFunction function;

    public static LlmToolDefinition function(String name, String description, Map<String, Object> parameters) {
        LlmToolDefinition definition = new LlmToolDefinition();
        LlmToolFunction function = new LlmToolFunction();
        function.setName(name);
        function.setDescription(description);
        function.setParameters(parameters);
        definition.setFunction(function);
        return definition;
    }
}
