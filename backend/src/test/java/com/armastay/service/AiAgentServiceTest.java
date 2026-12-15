package com.armastay.service;

import com.armastay.ai.client.LlmChatResult;
import com.armastay.ai.client.LlmClient;
import com.armastay.ai.client.LlmToolCall;
import com.armastay.ai.client.LlmToolCallFunction;
import com.armastay.ai.config.AiProperties;
import com.armastay.ai.converter.LlmMessageConverter;
import com.armastay.ai.tools.AiToolExecutor;
import com.armastay.ai.tools.AiToolSchemaProvider;
import com.armastay.ai.tools.DirectSearchFastPath;
import com.armastay.config.LlmConcurrencyLimiter;
import com.armastay.dto.Response;
import com.armastay.entity.ChatMessage;
import com.armastay.entity.ChatMessageRole;
import com.armastay.entity.Conversation;
import com.armastay.entity.User;
import com.armastay.service.chat.ChatMessageValidator;
import com.armastay.service.implementations.AiAgentService;
import com.armastay.service.interfaces.IConversationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AiAgentServiceTest {

    @Mock
    private IConversationService conversationService;

    @Mock
    private ChatMessageValidator chatMessageValidator;

    @Mock
    private LlmMessageConverter llmMessageConverter;

    @Mock
    private LlmClient llmClient;

    @Mock
    private AiToolSchemaProvider aiToolSchemaProvider;

    @Mock
    private AiToolExecutor aiToolExecutor;

    @Mock
    private AiProperties aiProperties;

    @Mock
    private LlmConcurrencyLimiter llmConcurrencyLimiter;

    @Mock
    private DirectSearchFastPath directSearchFastPath;

    @InjectMocks
    private AiAgentService aiAgentService;

    private Conversation conversation;
    private User user;

    @BeforeEach
    void setUp() {
        user = new User();
        user.setId(1L);
        user.setEmail("user@example.com");

        conversation = new Conversation();
        conversation.setId(10L);
        conversation.setUser(user);
        conversation.setCreatedAt(LocalDateTime.now());
        conversation.setUpdatedAt(LocalDateTime.now());

        lenient().when(llmConcurrencyLimiter.tryAcquire()).thenReturn(true);
        lenient().when(directSearchFastPath.trySearch(anyString())).thenReturn(Optional.empty());
    }

    @Test
    void processUserMessage_returnsAssistantReply() {
        when(aiProperties.isConfigured()).thenReturn(true);
        when(aiProperties.getMaxToolRounds()).thenReturn(5);
        when(chatMessageValidator.validateAndNormalizeContent("Find rooms in Yerevan"))
                .thenReturn("Find rooms in Yerevan");
        when(chatMessageValidator.normalizeContextLimit(null)).thenReturn(20);
        when(conversationService.requireOwnedConversation("user@example.com", 10L)).thenReturn(conversation);
        when(conversationService.getRecentMessagesForContext(eq(conversation), eq(20)))
                .thenReturn(Collections.emptyList());
        when(llmMessageConverter.toLlmMessages(anyList())).thenReturn(Collections.emptyList());
        when(aiToolSchemaProvider.getCompactToolDefinitions()).thenReturn(Collections.emptyList());
        when(llmClient.chatCompletion(anyList(), anyList()))
                .thenReturn(LlmChatResult.fromAssistantMessage("Here are some options in Yerevan.", "stop"));

        ChatMessage assistantMessage = new ChatMessage();
        assistantMessage.setId(2L);
        assistantMessage.setConversation(conversation);
        assistantMessage.setRole(ChatMessageRole.ASSISTANT);
        assistantMessage.setContent("Here are some options in Yerevan.");
        assistantMessage.setCreatedAt(LocalDateTime.now());

        when(conversationService.addMessage(
                eq("user@example.com"),
                eq(10L),
                eq(ChatMessageRole.USER),
                anyString(),
                isNull()
        )).thenReturn(new ChatMessage());

        when(conversationService.addMessage(
                eq("user@example.com"),
                eq(10L),
                eq(ChatMessageRole.ASSISTANT),
                eq("Here are some options in Yerevan."),
                isNull()
        )).thenReturn(assistantMessage);

        Response response = aiAgentService.processUserMessage("user@example.com", 10L, "Find rooms in Yerevan");

        assertEquals(200, response.getStatusCode());
        assertNotNull(response.getChatMessage());
        assertEquals("Here are some options in Yerevan.", response.getChatMessage().getContent());
    }

    @Test
    void processUserMessage_executesToolCallsBeforeFinalAnswer() {
        when(aiProperties.isConfigured()).thenReturn(true);
        when(aiProperties.getMaxToolRounds()).thenReturn(5);
        when(chatMessageValidator.validateAndNormalizeContent("List cities")).thenReturn("List cities");
        when(chatMessageValidator.normalizeContextLimit(null)).thenReturn(20);
        when(conversationService.requireOwnedConversation("user@example.com", 10L)).thenReturn(conversation);
        when(conversationService.getRecentMessagesForContext(eq(conversation), eq(20)))
                .thenReturn(Collections.emptyList());
        when(llmMessageConverter.toLlmMessages(anyList())).thenReturn(Collections.emptyList());
        when(aiToolSchemaProvider.getCompactToolDefinitions()).thenReturn(Collections.emptyList());

        LlmToolCallFunction function = new LlmToolCallFunction();
        function.setName("list_cities");
        function.setArguments("{}");
        LlmToolCall toolCall = new LlmToolCall();
        toolCall.setId("call_1");
        toolCall.setFunction(function);

        when(llmClient.chatCompletion(anyList(), anyList()))
                .thenReturn(LlmChatResult.fromToolCalls(List.of(toolCall), "tool_calls"))
                .thenReturn(LlmChatResult.fromAssistantMessage("Available cities: Yerevan, Sevan", "stop"));

        when(aiToolExecutor.executeAsJson("list_cities", "{}"))
                .thenReturn("{\"success\":true,\"data\":{\"cities\":[\"Yerevan\"]}}");

        when(conversationService.addMessage(anyString(), anyLong(), any(), anyString(), any()))
                .thenReturn(new ChatMessage());

        ChatMessage assistantMessage = new ChatMessage();
        assistantMessage.setId(3L);
        assistantMessage.setConversation(conversation);
        assistantMessage.setRole(ChatMessageRole.ASSISTANT);
        assistantMessage.setContent("Available cities: Yerevan, Sevan");
        assistantMessage.setCreatedAt(LocalDateTime.now());

        when(conversationService.addMessage(
                eq("user@example.com"),
                eq(10L),
                eq(ChatMessageRole.ASSISTANT),
                eq("Available cities: Yerevan, Sevan"),
                isNull()
        )).thenReturn(assistantMessage);

        Response response = aiAgentService.processUserMessage("user@example.com", 10L, "List cities");

        assertEquals(200, response.getStatusCode());
        verify(aiToolExecutor).executeAsJson("list_cities", "{}");
    }

    @Test
    void processUserMessage_returns429WhenConcurrencyLimitReached() {
        when(aiProperties.isConfigured()).thenReturn(true);
        when(llmConcurrencyLimiter.tryAcquire()).thenReturn(false);

        Response response = aiAgentService.processUserMessage("user@example.com", 10L, "Find rooms");

        assertEquals(429, response.getStatusCode());
        assertTrue(response.getMessage().toLowerCase().contains("busy"));
        verify(conversationService, never()).addMessage(anyString(), anyLong(), any(), anyString(), any());
        verify(llmClient, never()).chatCompletion(anyList(), anyList());
    }
}
