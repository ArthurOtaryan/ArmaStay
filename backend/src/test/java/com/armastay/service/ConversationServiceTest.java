package com.armastay.service;

import com.armastay.dto.Response;
import com.armastay.entity.ChatMessage;
import com.armastay.entity.ChatMessageRole;
import com.armastay.entity.Conversation;
import com.armastay.entity.User;
import com.armastay.exception.OurException;
import com.armastay.repository.ChatMessageRepository;
import com.armastay.repository.ConversationRepository;
import com.armastay.security.AuthenticatedUserResolver;
import com.armastay.service.chat.ChatMessageValidator;
import com.armastay.service.implementations.ConversationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ConversationServiceTest {

    @Mock
    private ConversationRepository conversationRepository;

    @Mock
    private ChatMessageRepository chatMessageRepository;

    @Mock
    private AuthenticatedUserResolver authenticatedUserResolver;

    @Mock
    private ChatMessageValidator chatMessageValidator;

    @InjectMocks
    private ConversationService conversationService;

    private User owner;
    private User otherUser;
    private Conversation conversation;

    @BeforeEach
    void setUp() {
        owner = new User();
        owner.setId(1L);
        owner.setEmail("owner@example.com");

        otherUser = new User();
        otherUser.setId(2L);
        otherUser.setEmail("other@example.com");

        conversation = new Conversation();
        conversation.setId(10L);
        conversation.setUser(owner);
        conversation.setCreatedAt(LocalDateTime.now());
        conversation.setUpdatedAt(LocalDateTime.now());
    }

    @Test
    void createConversation_success() {
        when(authenticatedUserResolver.requireUserByEmail(owner.getEmail())).thenReturn(owner);
        when(conversationRepository.save(any(Conversation.class))).thenAnswer(invocation -> {
            Conversation saved = invocation.getArgument(0);
            saved.setId(10L);
            saved.setCreatedAt(LocalDateTime.now());
            saved.setUpdatedAt(LocalDateTime.now());
            return saved;
        });

        Response response = conversationService.createConversation(owner.getEmail(), "Trip planning");

        assertEquals(200, response.getStatusCode());
        assertNotNull(response.getConversation());
        assertEquals("Trip planning", response.getConversation().getTitle());
    }

    @Test
    void getConversation_returns404ForOtherUser() {
        when(authenticatedUserResolver.requireUserByEmail(otherUser.getEmail())).thenReturn(otherUser);
        when(conversationRepository.findByIdAndUserId(10L, 2L)).thenReturn(Optional.empty());

        Response response = conversationService.getConversation(otherUser.getEmail(), 10L);

        assertEquals(404, response.getStatusCode());
        assertEquals("Conversation not found", response.getMessage());
    }

    @Test
    void deleteConversation_successForOwner() {
        when(authenticatedUserResolver.requireUserByEmail(owner.getEmail())).thenReturn(owner);
        when(conversationRepository.findByIdAndUserId(10L, 1L)).thenReturn(Optional.of(conversation));

        Response response = conversationService.deleteConversation(owner.getEmail(), 10L);

        assertEquals(200, response.getStatusCode());
        verify(conversationRepository).delete(conversation);
    }

    @Test
    void addMessage_updatesConversationAndPersistsMessage() {
        when(authenticatedUserResolver.requireUserByEmail(owner.getEmail())).thenReturn(owner);
        when(conversationRepository.findByIdAndUserId(10L, 1L)).thenReturn(Optional.of(conversation));
        when(chatMessageValidator.validateAndNormalizeContent("Find rooms in Yerevan"))
                .thenReturn("Find rooms in Yerevan");
        when(chatMessageRepository.save(any(ChatMessage.class))).thenAnswer(invocation -> {
            ChatMessage message = invocation.getArgument(0);
            message.setId(100L);
            message.setCreatedAt(LocalDateTime.now());
            return message;
        });
        when(conversationRepository.save(conversation)).thenReturn(conversation);

        ChatMessage savedMessage = conversationService.addMessage(
                owner.getEmail(), 10L, ChatMessageRole.USER, "Find rooms in Yerevan", null);

        assertEquals(ChatMessageRole.USER, savedMessage.getRole());
        assertEquals("Find rooms in Yerevan", savedMessage.getContent());
        verify(chatMessageRepository).save(any(ChatMessage.class));
        verify(conversationRepository).save(conversation);
    }

    @Test
    void getMessages_returnsPaginatedHistoryForOwner() {
        ChatMessage message = new ChatMessage();
        message.setId(1L);
        message.setConversation(conversation);
        message.setRole(ChatMessageRole.USER);
        message.setContent("Hello");
        message.setCreatedAt(LocalDateTime.now());

        Page<ChatMessage> page = new PageImpl<>(List.of(message));
        when(authenticatedUserResolver.requireUserByEmail(owner.getEmail())).thenReturn(owner);
        when(conversationRepository.findByIdAndUserId(10L, 1L)).thenReturn(Optional.of(conversation));
        when(chatMessageValidator.normalizePage(0)).thenReturn(0);
        when(chatMessageValidator.normalizePageSize(20)).thenReturn(20);
        when(chatMessageRepository.findByConversationIdOrderByIdAsc(eq(10L), any(Pageable.class)))
                .thenReturn(page);

        Response response = conversationService.getMessages(owner.getEmail(), 10L, 0, 20);

        assertEquals(200, response.getStatusCode());
        assertEquals(1, response.getChatMessageList().size());
        assertEquals("Hello", response.getChatMessageList().get(0).getContent());
    }

    @Test
    void getRecentMessagesForContext_returnsLimitedWindowInAscendingOrder() {
        ChatMessage older = new ChatMessage();
        older.setId(1L);
        older.setConversation(conversation);
        older.setRole(ChatMessageRole.USER);
        older.setContent("First");

        ChatMessage newer = new ChatMessage();
        newer.setId(2L);
        newer.setConversation(conversation);
        newer.setRole(ChatMessageRole.ASSISTANT);
        newer.setContent("Second");

        when(chatMessageValidator.normalizeContextLimit(20)).thenReturn(20);
        when(chatMessageRepository.findByConversationIdOrderByIdDesc(eq(10L), any(Pageable.class)))
                .thenReturn(Arrays.asList(newer, older));

        List<ChatMessage> contextMessages = conversationService.getRecentMessagesForContext(conversation, 20);

        assertEquals(2, contextMessages.size());
        assertEquals(1L, contextMessages.get(0).getId());
        assertEquals(2L, contextMessages.get(1).getId());
    }

    @Test
    void requireOwnedConversation_throwsForForeignUser() {
        when(authenticatedUserResolver.requireUserByEmail(otherUser.getEmail())).thenReturn(otherUser);
        when(conversationRepository.findByIdAndUserId(10L, 2L)).thenReturn(Optional.empty());

        OurException exception = assertThrows(OurException.class,
                () -> conversationService.requireOwnedConversation(otherUser.getEmail(), 10L));

        assertEquals("Conversation not found", exception.getMessage());
    }

    @Test
    void getUserConversations_returnsOnlyOwnerList() {
        when(authenticatedUserResolver.requireUserByEmail(owner.getEmail())).thenReturn(owner);
        when(conversationRepository.findByUserIdOrderByUpdatedAtDesc(1L))
                .thenReturn(Collections.singletonList(conversation));

        Response response = conversationService.getUserConversations(owner.getEmail());

        assertEquals(200, response.getStatusCode());
        assertEquals(1, response.getConversationList().size());
        assertEquals(10L, response.getConversationList().get(0).getId());
    }
}
