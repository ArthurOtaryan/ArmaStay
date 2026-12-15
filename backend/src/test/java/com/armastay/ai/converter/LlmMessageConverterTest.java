package com.armastay.ai.converter;

import com.armastay.ai.client.LlmMessage;
import com.armastay.ai.config.AiProperties;
import com.armastay.ai.config.ResponseLanguageMode;
import com.armastay.ai.prompt.AiSystemPromptProvider;
import com.armastay.ai.support.StayDateRangeResolver;
import com.armastay.entity.ChatMessage;
import com.armastay.entity.ChatMessageRole;
import com.armastay.entity.Conversation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LlmMessageConverterTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Yerevan");
    private static final LocalDate TODAY = LocalDate.of(2026, 9, 2);

    private LlmMessageConverter converter;

    @BeforeEach
    void setUp() {
        AiProperties aiProperties = new AiProperties();
        aiProperties.setResponseLanguageMode(ResponseLanguageMode.AUTO);
        aiProperties.setDefaultMinAvgRating(4.0);

        Clock clock = Clock.fixed(TODAY.atStartOfDay(ZONE).toInstant(), ZONE);
        AiSystemPromptProvider promptProvider = new AiSystemPromptProvider(aiProperties, clock);
        StayDateRangeResolver dateResolver = new StayDateRangeResolver(clock);

        converter = new LlmMessageConverter();
        ReflectionTestUtils.setField(converter, "aiSystemPromptProvider", promptProvider);
        ReflectionTestUtils.setField(converter, "stayDateRangeResolver", dateResolver);
    }

    @Test
    void toLlmMessages_includesSystemPromptAndUserMessages() {
        Conversation conversation = new Conversation();
        conversation.setId(1L);

        ChatMessage userMessage = new ChatMessage();
        userMessage.setConversation(conversation);
        userMessage.setRole(ChatMessageRole.USER);
        userMessage.setContent("Find Deluxe in Yerevan");

        List<LlmMessage> messages = converter.toLlmMessages(List.of(userMessage));

        assertEquals(2, messages.size());
        assertEquals("system", messages.get(0).getRole());
        assertTrue(messages.get(0).getContent().contains("booking assistant"));
        assertEquals("user", messages.get(1).getRole());
        assertEquals("Find Deluxe in Yerevan", messages.get(1).getContent());
    }

    @Test
    void toLlmMessages_includesCompressedPreviousToolFacts() {
        ChatMessage userMessage = new ChatMessage();
        userMessage.setRole(ChatMessageRole.USER);
        userMessage.setContent("Find rooms in Yerevan");

        ChatMessage toolMessage = new ChatMessage();
        toolMessage.setRole(ChatMessageRole.TOOL);
        toolMessage.setToolName("search_rooms");
        toolMessage.setContent("{\"rooms\":[{\"id\":1,\"city\":\"Yerevan\"}],\"count\":1}");

        ChatMessage followUp = new ChatMessage();
        followUp.setRole(ChatMessageRole.USER);
        followUp.setContent("From 10 to 15 October, two guests");

        List<LlmMessage> messages = converter.toLlmMessages(List.of(userMessage, toolMessage, followUp));

        assertEquals(4, messages.size());
        assertEquals("system", messages.get(0).getRole());
        assertEquals("system", messages.get(1).getRole());
        assertTrue(messages.get(1).getContent().contains("Previous tool results"));
        assertTrue(messages.get(1).getContent().contains("search_rooms"));
        assertTrue(messages.get(1).getContent().contains("Yerevan"));
        assertEquals("user", messages.get(2).getRole());
        assertEquals("user", messages.get(3).getRole());
        assertTrue(messages.get(3).getContent().contains("checkInDate=2026-10-10"));
        assertTrue(messages.get(3).getContent().contains("checkOutDate=2026-10-15"));
    }

    @Test
    void toLlmMessages_appendsResolvedNovemberDatesHint() {
        ChatMessage userMessage = new ChatMessage();
        userMessage.setRole(ChatMessageRole.USER);
        userMessage.setContent("Find a room near Sevan available november 15-november30");

        List<LlmMessage> messages = converter.toLlmMessages(List.of(userMessage));

        assertEquals(2, messages.size());
        String userContent = messages.get(1).getContent();
        assertTrue(userContent.contains("near Sevan"));
        assertTrue(userContent.contains("checkInDate=2026-11-15"));
        assertTrue(userContent.contains("checkOutDate=2026-11-30"));
        assertTrue(userContent.contains("do not ask for dates again"));
    }

    @Test
    void toLlmMessages_armenianQueryAsksForArmenianReply() {
        ChatMessage userMessage = new ChatMessage();
        userMessage.setRole(ChatMessageRole.USER);
        userMessage.setContent("Սևանի մոտ տուն գտիր");

        List<LlmMessage> messages = converter.toLlmMessages(List.of(userMessage));

        assertTrue(messages.get(0).getContent().contains("Always respond in Armenian"));
    }
}
