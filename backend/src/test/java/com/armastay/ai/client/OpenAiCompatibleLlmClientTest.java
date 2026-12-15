package com.armastay.ai.client;

import com.armastay.ai.config.AiProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpEntity;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OpenAiCompatibleLlmClientTest {

    @Mock
    private RestTemplate llmRestTemplate;

    private AiProperties aiProperties;
    private OpenAiCompatibleLlmClient llmClient;

    @BeforeEach
    void setUp() {
        aiProperties = new AiProperties();
        aiProperties.getOpenai().setApiKey("test-api-key");
        aiProperties.getOpenai().setBaseUrl("https://api.openai.com/v1");
        aiProperties.getOpenai().setModel("gpt-4o-mini");
        llmClient = new OpenAiCompatibleLlmClient(aiProperties, llmRestTemplate);
    }

    @Test
    void chatCompletion_throwsWhenApiKeyMissing() {
        aiProperties.getOpenai().setApiKey("");

        LlmException exception = assertThrows(LlmException.class,
                () -> llmClient.chatCompletion(Collections.singletonList(LlmMessage.user("Hi")), Collections.emptyList()));

        assertEquals(LlmFailureType.CONFIGURATION_ERROR, exception.getFailureType());
    }

    @Test
    void chatCompletion_returnsAssistantMessage() {
        LlmChatResponse response = new LlmChatResponse();
        LlmChatChoice choice = new LlmChatChoice();
        LlmMessage assistantMessage = LlmMessage.assistant("Hello, how can I help?");
        choice.setMessage(assistantMessage);
        choice.setFinishReason("stop");
        response.setChoices(List.of(choice));

        when(llmRestTemplate.postForEntity(
                eq("https://api.openai.com/v1/chat/completions"),
                ArgumentMatchers.<HttpEntity<LlmChatRequest>>any(),
                eq(LlmChatResponse.class)
        )).thenReturn(ResponseEntity.ok(response));

        LlmChatResult result = llmClient.chatCompletion(
                Collections.singletonList(LlmMessage.user("Find rooms in Yerevan")),
                Collections.emptyList()
        );

        assertFalse(result.isHasToolCalls());
        assertEquals("Hello, how can I help?", result.getAssistantContent());
    }

    @Test
    void chatCompletion_returnsToolCalls() {
        LlmToolCallFunction function = new LlmToolCallFunction();
        function.setName(AiToolNames.LIST_CITIES);
        function.setArguments("{}");

        LlmToolCall toolCall = new LlmToolCall();
        toolCall.setId("call_1");
        toolCall.setType("function");
        toolCall.setFunction(function);

        LlmChatResponse response = new LlmChatResponse();
        LlmChatChoice choice = new LlmChatChoice();
        choice.setMessage(LlmMessage.assistantWithToolCalls(List.of(toolCall)));
        choice.setFinishReason("tool_calls");
        response.setChoices(List.of(choice));

        when(llmRestTemplate.postForEntity(
                eq("https://api.openai.com/v1/chat/completions"),
                ArgumentMatchers.<HttpEntity<LlmChatRequest>>any(),
                eq(LlmChatResponse.class)
        )).thenReturn(ResponseEntity.ok(response));

        LlmChatResult result = llmClient.chatCompletion(
                Collections.singletonList(LlmMessage.user("What cities are available?")),
                Collections.emptyList()
        );

        assertTrue(result.isHasToolCalls());
        assertEquals(1, result.getToolCalls().size());
        assertEquals(AiToolNames.LIST_CITIES, result.getToolCalls().get(0).getFunction().getName());
    }

    private static LlmChatResponse answer(String content) {
        LlmChatResponse response = new LlmChatResponse();
        LlmChatChoice choice = new LlmChatChoice();
        choice.setMessage(LlmMessage.assistant(content));
        choice.setFinishReason("stop");
        response.setChoices(List.of(choice));
        return response;
    }

    private static com.fasterxml.jackson.databind.JsonNode schema() throws Exception {
        return new com.fasterxml.jackson.databind.ObjectMapper().readTree(
                "{\"type\":\"object\",\"properties\":{\"city\":{\"type\":[\"string\",\"null\"]}}}");
    }

    @Test
    void structuredCompletion_sendsJsonSchemaAndReturnsTheObject() throws Exception {
        org.mockito.ArgumentCaptor<HttpEntity<LlmChatRequest>> sent = org.mockito.ArgumentCaptor.forClass(HttpEntity.class);
        when(llmRestTemplate.postForEntity(eq("https://api.openai.com/v1/chat/completions"), sent.capture(), eq(LlmChatResponse.class)))
                .thenReturn(ResponseEntity.ok(answer("{\"city\":\"Gyumri\"}")));

        var json = llmClient.structuredCompletion(List.of(LlmMessage.user("Гюмри")), "search_intent", schema());

        assertEquals("Gyumri", json.get("city").asText());
        assertEquals("json_schema", sent.getValue().getBody().getResponseFormat().get("type"));
        assertEquals(0.0, sent.getValue().getBody().getTemperature());
    }

    @Test
    void structuredCompletion_fallsBackToJsonObjectWhenSchemaIsRejected() throws Exception {
        org.mockito.ArgumentCaptor<HttpEntity<LlmChatRequest>> sent = org.mockito.ArgumentCaptor.forClass(HttpEntity.class);
        when(llmRestTemplate.postForEntity(eq("https://api.openai.com/v1/chat/completions"), sent.capture(), eq(LlmChatResponse.class)))
                .thenThrow(org.springframework.web.client.HttpClientErrorException.create(
                        org.springframework.http.HttpStatus.BAD_REQUEST, "bad", null, null, null))
                .thenReturn(ResponseEntity.ok(answer("Sure! ```json\n{\"city\":\"Dilijan\",\"note\":1}\n```")));

        var json = llmClient.structuredCompletion(List.of(LlmMessage.user("Дилижан")), "search_intent", schema());

        assertEquals("Dilijan", json.get("city").asText());
        assertFalse(json.has("note"));
        LlmChatRequest second = sent.getAllValues().get(1).getBody();
        assertEquals("json_object", second.getResponseFormat().get("type"));
        assertTrue(second.getMessages().get(0).getContent().contains("JSON Schema"));
    }

    @Test
    void structuredCompletion_rejectsAnswersThatAreNotTheRequestedJson() throws Exception {
        when(llmRestTemplate.postForEntity(eq("https://api.openai.com/v1/chat/completions"),
                ArgumentMatchers.<HttpEntity<LlmChatRequest>>any(), eq(LlmChatResponse.class)))
                .thenReturn(ResponseEntity.ok(answer("I think you mean Yerevan")))
                .thenReturn(ResponseEntity.ok(answer("{\"city\":42}")));

        LlmException prose = assertThrows(LlmException.class,
                () -> llmClient.structuredCompletion(List.of(LlmMessage.user("x")), "search_intent", schema()));
        LlmException wrongType = assertThrows(LlmException.class,
                () -> llmClient.structuredCompletion(List.of(LlmMessage.user("x")), "search_intent", schema()));

        assertEquals(LlmFailureType.INVALID_STRUCTURED_OUTPUT, prose.getFailureType());
        assertEquals(LlmFailureType.INVALID_STRUCTURED_OUTPUT, wrongType.getFailureType());
    }
}
