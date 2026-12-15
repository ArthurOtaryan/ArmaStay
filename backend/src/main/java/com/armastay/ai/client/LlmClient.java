package com.armastay.ai.client;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;
import java.util.function.Consumer;

public interface LlmClient {

    LlmChatResult chatCompletion(List<LlmMessage> messages, List<LlmToolDefinition> tools);

    LlmChatResult streamCompletion(List<LlmMessage> messages, Consumer<String> onDelta);

    /**
     * One JSON object that matches {@code jsonSchema}. The model only extracts data: callers validate
     * and convert the values, nothing here touches the database.
     *
     * @throws LlmException with INVALID_STRUCTURED_OUTPUT when the answer is not JSON of that shape
     */
    default JsonNode structuredCompletion(List<LlmMessage> messages, String schemaName, JsonNode jsonSchema) {
        throw new LlmException(LlmFailureType.CONFIGURATION_ERROR, "Structured output is not supported by this client");
    }
}
