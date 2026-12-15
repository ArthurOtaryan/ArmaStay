package com.armastay.ai.tools;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class AiToolResult {

    private boolean success;
    private String toolName;
    private String message;
    private Object data;
    private String errorCode;

    public static AiToolResult success(String toolName, String message, Object data) {
        AiToolResult result = new AiToolResult();
        result.setSuccess(true);
        result.setToolName(toolName);
        result.setMessage(message);
        result.setData(data);
        return result;
    }

    public static AiToolResult failure(String toolName, String message) {
        AiToolResult result = new AiToolResult();
        result.setSuccess(false);
        result.setToolName(toolName);
        result.setMessage(message);
        result.setErrorCode("VALIDATION_ERROR");
        return result;
    }

    public static AiToolResult failure(String toolName, String message, String errorCode) {
        AiToolResult result = failure(toolName, message);
        result.setErrorCode(errorCode);
        return result;
    }
}
