package com.armastay.ai.client;

public class LlmException extends RuntimeException {

    private final LlmFailureType failureType;

    public LlmException(LlmFailureType failureType, String message) {
        super(message);
        this.failureType = failureType;
    }

    public LlmException(LlmFailureType failureType, String message, Throwable cause) {
        super(message, cause);
        this.failureType = failureType;
    }

    public LlmFailureType getFailureType() {
        return failureType;
    }
}
