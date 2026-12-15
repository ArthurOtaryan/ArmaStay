package com.armastay.ai.tools;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class AiToolRegistry {

    private final Map<String, AiTool> toolsByName = new HashMap<>();

    public AiToolRegistry(List<AiTool> tools) {
        for (AiTool tool : tools) {
            toolsByName.put(tool.getName(), tool);
        }
    }

    public boolean isAllowed(String toolName) {
        return toolsByName.containsKey(toolName);
    }

    public AiTool getTool(String toolName) {
        return toolsByName.get(toolName);
    }

    public List<String> getAllowedToolNames() {
        return toolsByName.keySet().stream().sorted().toList();
    }
}
