package com.armastay.ai.tools;

import java.util.Map;

public interface AiTool {

    String getName();

    AiToolResult execute(Map<String, Object> arguments);
}
