package com.armastay.ai.client;

public enum LlmFailureType {
    CONFIGURATION_ERROR,
    SERVICE_UNAVAILABLE,
    TIMEOUT,
    RATE_LIMIT,
    INVALID_RESPONSE,
    PROVIDER_ERROR,
    /** The model answered, but not with JSON that matches the requested schema. */
    INVALID_STRUCTURED_OUTPUT
}
