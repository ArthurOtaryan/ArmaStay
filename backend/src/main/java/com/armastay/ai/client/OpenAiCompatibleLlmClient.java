package com.armastay.ai.client;

import com.armastay.ai.config.AiProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

@Service
public class OpenAiCompatibleLlmClient implements LlmClient {

    private static final Logger log = LoggerFactory.getLogger(OpenAiCompatibleLlmClient.class);

    private static final long RETRY_PAUSE_MS = 400L;

    private final AiProperties aiProperties;
    private final RestTemplate llmRestTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    public OpenAiCompatibleLlmClient(
            AiProperties aiProperties,
            @Qualifier("llmRestTemplate") RestTemplate llmRestTemplate
    ) {
        this.aiProperties = aiProperties;
        this.llmRestTemplate = llmRestTemplate;
    }

    @Override
    public LlmChatResult chatCompletion(List<LlmMessage> messages, List<LlmToolDefinition> tools) {
        if (!aiProperties.isConfigured()) {
            throw new LlmException(LlmFailureType.CONFIGURATION_ERROR, "AI provider API key is not configured");
        }

        LlmChatRequest request = buildRequest(messages, tools);
        return mapResponse(post(request));
    }

    @Override
    public JsonNode structuredCompletion(List<LlmMessage> messages, String schemaName, JsonNode jsonSchema) {
        if (!aiProperties.isConfigured()) {
            throw new LlmException(LlmFailureType.CONFIGURATION_ERROR, "AI provider API key is not configured");
        }
        Map<String, Object> jsonSchemaFormat = new LinkedHashMap<>();
        jsonSchemaFormat.put("type", "json_schema");
        jsonSchemaFormat.put("json_schema", Map.of("name", schemaName, "strict", true, "schema", jsonSchema));
        try {
            return readStructured(post(structuredRequest(messages, jsonSchemaFormat)), jsonSchema);
        } catch (LlmException exception) {
            // 4xx: this provider or model does not take json_schema. Anything else is a real failure.
            if (exception.getFailureType() != LlmFailureType.PROVIDER_ERROR) {
                throw exception;
            }
            log.info("Provider rejected response_format json_schema, retrying with json_object");
        }
        List<LlmMessage> withSchema = new ArrayList<>();
        withSchema.add(LlmMessage.system("Answer with one JSON object only, no other text. "
                + "It must match this JSON Schema:\n" + jsonSchema));
        withSchema.addAll(messages);
        return readStructured(post(structuredRequest(withSchema, Map.of("type", "json_object"))), jsonSchema);
    }

    private LlmChatRequest structuredRequest(List<LlmMessage> messages, Map<String, Object> responseFormat) {
        LlmChatRequest request = buildRequest(messages, List.of());
        request.setResponseFormat(responseFormat);
        request.setMaxTokens(Math.max(aiProperties.getMaxTokens(), aiProperties.getStructuredMaxTokens()));
        if (!isGemini()) {
            request.setTemperature(0.0);
        }
        return request;
    }

    private JsonNode readStructured(LlmChatResponse response, JsonNode jsonSchema) {
        String content = mapResponse(response).getAssistantContent();
        if (content == null || content.isBlank()) {
            throw new LlmException(LlmFailureType.INVALID_STRUCTURED_OUTPUT, "AI provider returned no JSON");
        }
        String text = content.trim();
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        if (start < 0 || end <= start) {
            throw new LlmException(LlmFailureType.INVALID_STRUCTURED_OUTPUT, "AI provider answer is not a JSON object");
        }
        try {
            return StructuredOutputValidator.validate(objectMapper.readTree(text.substring(start, end + 1)), jsonSchema);
        } catch (LlmException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new LlmException(LlmFailureType.INVALID_STRUCTURED_OUTPUT, "AI provider answer is not valid JSON", exception);
        }
    }

    private LlmChatResponse post(LlmChatRequest request) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(aiProperties.getOpenai().getApiKey());

        HttpEntity<LlmChatRequest> entity = new HttpEntity<>(request, headers);
        long startedAt = System.currentTimeMillis();

        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                ResponseEntity<LlmChatResponse> responseEntity = llmRestTemplate.postForEntity(
                        aiProperties.getChatCompletionsUrl(),
                        entity,
                        LlmChatResponse.class
                );

                long durationMs = System.currentTimeMillis() - startedAt;
                log.info("LLM chat completion succeeded in {} ms, model={}", durationMs, aiProperties.getOpenai().getModel());

                return responseEntity.getBody();
            } catch (ResourceAccessException exception) {
                log.error("LLM request timed out or failed to connect: {}", exception.getMessage());
                throw new LlmException(LlmFailureType.TIMEOUT, "AI provider request timed out", exception);
            } catch (HttpStatusCodeException exception) {
                if (attempt == 0 && isRetryableStatus(exception.getStatusCode().value())) {
                    pauseBeforeRetry();
                    continue;
                }
                LlmFailureType failureType = mapHttpFailure(exception);
                log.error("LLM provider returned status {}: {}", exception.getStatusCode().value(), exception.getMessage());
                throw new LlmException(failureType, "AI provider request failed", exception);
            } catch (Exception exception) {
                log.error("Unexpected LLM client error: {}", exception.getMessage());
                throw new LlmException(LlmFailureType.SERVICE_UNAVAILABLE, "AI provider is unavailable", exception);
            }
        }
        throw new LlmException(LlmFailureType.SERVICE_UNAVAILABLE, "AI provider is unavailable");
    }

    @Override
    public LlmChatResult streamCompletion(List<LlmMessage> messages, Consumer<String> onDelta) {
        if (!aiProperties.isConfigured()) {
            throw new LlmException(LlmFailureType.CONFIGURATION_ERROR, "AI provider API key is not configured");
        }

        LlmChatRequest request = buildRequest(messages, List.of());
        request.setStream(true);

        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                String body = objectMapper.writeValueAsString(request);
                HttpRequest httpRequest = HttpRequest.newBuilder()
                        .uri(java.net.URI.create(aiProperties.getChatCompletionsUrl()))
                        .timeout(Duration.ofMillis(aiProperties.getReadTimeoutMs()))
                        .header("Authorization", "Bearer " + aiProperties.getOpenai().getApiKey())
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body))
                        .build();

                HttpResponse<java.util.stream.Stream<String>> response = httpClient.send(
                        httpRequest,
                        HttpResponse.BodyHandlers.ofLines()
                );
                if (attempt == 0 && isRetryableStatus(response.statusCode())) {
                    pauseBeforeRetry();
                    continue;
                }
                if (response.statusCode() >= 400) {
                    throw new LlmException(mapStatus(response.statusCode()), "AI provider request failed");
                }

                StringBuilder answer = new StringBuilder();
                try (java.util.stream.Stream<String> lines = response.body()) {
                    lines.forEach(line -> appendStreamDelta(line, answer, onDelta));
                }
                return LlmChatResult.fromAssistantMessage(answer.toString(), "stop");
            } catch (HttpTimeoutException exception) {
                throw new LlmException(LlmFailureType.TIMEOUT, "AI provider request timed out", exception);
            } catch (LlmException exception) {
                throw exception;
            } catch (Exception exception) {
                throw new LlmException(LlmFailureType.SERVICE_UNAVAILABLE, "AI provider is unavailable", exception);
            }
        }
        throw new LlmException(LlmFailureType.SERVICE_UNAVAILABLE, "AI provider is unavailable");
    }

    private LlmChatRequest buildRequest(List<LlmMessage> messages, List<LlmToolDefinition> tools) {
        LlmChatRequest request = new LlmChatRequest();
        request.setModel(aiProperties.getOpenai().getModel());
        request.setMessages(messages);
        request.setMaxTokens(aiProperties.getMaxTokens());
        if (tools != null && !tools.isEmpty()) {
            request.setTools(tools);
            request.setToolChoice("auto");
        }
        if (!isGemini()) {
            request.setTemperature(aiProperties.getTemperature());
        }
        String reasoningEffort = aiProperties.getOpenai().getReasoningEffort();
        if (reasoningEffort != null && !reasoningEffort.isBlank()) {
            request.setReasoningEffort(reasoningEffort.trim());
        }
        if (isLocalOllama()) {
            request.setKeepAlive("30m");
        }
        return request;
    }

    private void appendStreamDelta(String line, StringBuilder answer, Consumer<String> onDelta) {
        if (line == null || !line.startsWith("data:")) {
            return;
        }
        String payload = line.substring(5).trim();
        if (payload.isEmpty() || "[DONE]".equals(payload)) {
            return;
        }
        try {
            JsonNode content = objectMapper.readTree(payload)
                    .path("choices").path(0).path("delta").path("content");
            if (content.isMissingNode() || content.isNull()) {
                return;
            }
            String text = content.asText("");
            if (text.isEmpty()) {
                return;
            }
            answer.append(text);
            if (onDelta != null) {
                onDelta.accept(text);
            }
        } catch (Exception exception) {
            log.warn("Skipped an unreadable stream chunk");
        }
    }

    private boolean isRetryableStatus(int status) {
        return status == 429 || status == 503;
    }

    private LlmFailureType mapStatus(int status) {
        if (status == 429) {
            return LlmFailureType.RATE_LIMIT;
        }
        if (status >= 400 && status < 500) {
            return LlmFailureType.PROVIDER_ERROR;
        }
        return LlmFailureType.SERVICE_UNAVAILABLE;
    }

    private void pauseBeforeRetry() {
        try {
            Thread.sleep(RETRY_PAUSE_MS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private LlmChatResult mapResponse(LlmChatResponse response) {
        if (response == null) {
            throw new LlmException(LlmFailureType.INVALID_RESPONSE, "AI provider returned an empty response");
        }

        if (response.getError() != null) {
            String providerMessage = response.getError().getMessage() != null
                    ? response.getError().getMessage()
                    : "AI provider error";
            LlmFailureType failureType = mapProviderError(response.getError());
            throw new LlmException(failureType, providerMessage);
        }

        if (response.getChoices() == null || response.getChoices().isEmpty()) {
            throw new LlmException(LlmFailureType.INVALID_RESPONSE, "AI provider returned no choices");
        }

        LlmChatChoice choice = response.getChoices().get(0);
        LlmMessage message = choice.getMessage();
        if (message == null) {
            throw new LlmException(LlmFailureType.INVALID_RESPONSE, "AI provider returned an empty assistant message");
        }

        if (message.getToolCalls() != null && !message.getToolCalls().isEmpty()) {
            return LlmChatResult.fromToolCalls(message.getToolCalls(), choice.getFinishReason());
        }

        return LlmChatResult.fromAssistantMessage(message.getContent(), choice.getFinishReason());
    }

    private LlmFailureType mapHttpFailure(HttpStatusCodeException exception) {
        HttpStatus status = HttpStatus.resolve(exception.getStatusCode().value());
        if (status == HttpStatus.TOO_MANY_REQUESTS) {
            return LlmFailureType.RATE_LIMIT;
        }
        if (status != null && status.is4xxClientError()) {
            return LlmFailureType.PROVIDER_ERROR;
        }
        return LlmFailureType.SERVICE_UNAVAILABLE;
    }

    private LlmFailureType mapProviderError(LlmChatError error) {
        if (error.getType() != null && error.getType().contains("rate_limit")) {
            return LlmFailureType.RATE_LIMIT;
        }
        return LlmFailureType.PROVIDER_ERROR;
    }

    private boolean isLocalOllama() {
        String baseUrl = aiProperties.getOpenai().getBaseUrl();
        return baseUrl != null && (baseUrl.contains("11434") || baseUrl.contains("localhost")
                || baseUrl.contains("127.0.0.1"));
    }

    private boolean isGemini() {
        String baseUrl = aiProperties.getOpenai().getBaseUrl();
        String model = aiProperties.getOpenai().getModel();
        return (baseUrl != null && baseUrl.contains("generativelanguage.googleapis.com"))
                || (model != null && model.toLowerCase().startsWith("gemini"));
    }
}
