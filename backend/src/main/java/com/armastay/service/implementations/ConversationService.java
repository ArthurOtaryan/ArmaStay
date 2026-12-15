package com.armastay.service.implementations;

import com.armastay.dto.ChatMessagePageDTO;
import com.armastay.dto.ConversationDTO;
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
import com.armastay.service.interfaces.IConversationService;
import com.armastay.utils.Utils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;

@Service
public class ConversationService implements IConversationService {

    @Autowired
    private ConversationRepository conversationRepository;

    @Autowired
    private ChatMessageRepository chatMessageRepository;

    @Autowired
    private AuthenticatedUserResolver authenticatedUserResolver;

    @Autowired
    private ChatMessageValidator chatMessageValidator;

    @Override
    @Transactional
    public Response createConversation(String userEmail, String title) {
        Response response = new Response();

        try {
            User user = authenticatedUserResolver.requireUserByEmail(userEmail);
            Conversation conversation = new Conversation();
            conversation.setUser(user);
            if (title != null && !title.isBlank()) {
                conversation.setTitle(title.trim());
            }

            Conversation savedConversation = conversationRepository.save(conversation);
            ConversationDTO conversationDTO = Utils.mapConversationEntityToConversationDTO(savedConversation);

            response.setStatusCode(200);
            response.setMessage("successful");
            response.setConversation(conversationDTO);
        } catch (OurException e) {
            response.setStatusCode(mapOurExceptionToStatus(e));
            response.setMessage(e.getMessage());
        } catch (Exception e) {
            response.setStatusCode(500);
            response.setMessage("Error creating conversation");
        }
        return response;
    }

    @Override
    public Response getUserConversations(String userEmail) {
        Response response = new Response();

        try {
            User user = authenticatedUserResolver.requireUserByEmail(userEmail);
            List<ConversationDTO> conversations = conversationRepository.findByUserIdOrderByUpdatedAtDesc(user.getId())
                    .stream()
                    .map(Utils::mapConversationEntityToConversationDTO)
                    .toList();

            response.setStatusCode(200);
            response.setMessage("successful");
            response.setConversationList(conversations);
        } catch (OurException e) {
            response.setStatusCode(mapOurExceptionToStatus(e));
            response.setMessage(e.getMessage());
        } catch (Exception e) {
            response.setStatusCode(500);
            response.setMessage("Error retrieving conversations");
        }
        return response;
    }

    @Override
    public Response getConversation(String userEmail, Long conversationId) {
        Response response = new Response();

        try {
            Conversation conversation = requireOwnedConversation(userEmail, conversationId);
            response.setStatusCode(200);
            response.setMessage("successful");
            response.setConversation(Utils.mapConversationEntityToConversationDTO(conversation));
        } catch (OurException e) {
            response.setStatusCode(mapOurExceptionToStatus(e));
            response.setMessage(e.getMessage());
        } catch (Exception e) {
            response.setStatusCode(500);
            response.setMessage("Error retrieving conversation");
        }
        return response;
    }

    @Override
    @Transactional
    public Response deleteConversation(String userEmail, Long conversationId) {
        Response response = new Response();

        try {
            Conversation conversation = requireOwnedConversation(userEmail, conversationId);
            conversationRepository.delete(conversation);
            response.setStatusCode(200);
            response.setMessage("successful");
        } catch (OurException e) {
            response.setStatusCode(mapOurExceptionToStatus(e));
            response.setMessage(e.getMessage());
        } catch (Exception e) {
            response.setStatusCode(500);
            response.setMessage("Error deleting conversation");
        }
        return response;
    }

    @Override
    public Response getMessages(String userEmail, Long conversationId, Integer page, Integer size) {
        Response response = new Response();

        try {
            requireOwnedConversation(userEmail, conversationId);
            int normalizedPage = chatMessageValidator.normalizePage(page);
            int normalizedSize = chatMessageValidator.normalizePageSize(size);
            Pageable pageable = PageRequest.of(normalizedPage, normalizedSize);

            Page<ChatMessage> messagePage = chatMessageRepository.findByConversationIdOrderByIdAsc(
                    conversationId, pageable);

            ChatMessagePageDTO pageDTO = new ChatMessagePageDTO();
            pageDTO.setMessages(messagePage.getContent().stream()
                    .map(Utils::mapChatMessageEntityToChatMessageDTO)
                    .toList());
            pageDTO.setPage(messagePage.getNumber());
            pageDTO.setSize(messagePage.getSize());
            pageDTO.setTotalElements(messagePage.getTotalElements());
            pageDTO.setTotalPages(messagePage.getTotalPages());

            response.setStatusCode(200);
            response.setMessage("successful");
            response.setData(pageDTO);
            response.setChatMessageList(pageDTO.getMessages());
        } catch (OurException e) {
            response.setStatusCode(mapOurExceptionToStatus(e));
            response.setMessage(e.getMessage());
        } catch (Exception e) {
            response.setStatusCode(500);
            response.setMessage("Error retrieving messages");
        }
        return response;
    }

    @Override
    @Transactional
    public ChatMessage addMessage(String userEmail, Long conversationId, ChatMessageRole role, String content, String toolName) {
        Conversation conversation = requireOwnedConversation(userEmail, conversationId);
        chatMessageValidator.validateRole(role);
        String normalizedContent = chatMessageValidator.validateAndNormalizeContent(content);

        ChatMessage message = new ChatMessage();
        message.setConversation(conversation);
        message.setRole(role);
        message.setContent(normalizedContent);
        if (toolName != null && !toolName.isBlank()) {
            message.setToolName(toolName.trim());
        }

        ChatMessage savedMessage = chatMessageRepository.save(message);
        conversation.touch();
        conversationRepository.save(conversation);

        return savedMessage;
    }

    @Override
    public List<ChatMessage> getRecentMessagesForContext(Conversation conversation, int limit) {
        int normalizedLimit = chatMessageValidator.normalizeContextLimit(limit);
        Pageable pageable = PageRequest.of(0, normalizedLimit);
        List<ChatMessage> recentMessages = chatMessageRepository.findByConversationIdOrderByIdDesc(
                conversation.getId(), pageable);
        Collections.reverse(recentMessages);
        return recentMessages;
    }

    @Override
    public Conversation requireOwnedConversation(String userEmail, Long conversationId) {
        User user = authenticatedUserResolver.requireUserByEmail(userEmail);
        return conversationRepository.findByIdAndUserId(conversationId, user.getId())
                .orElseThrow(() -> new OurException("Conversation not found", 404));
    }

    private int mapOurExceptionToStatus(OurException exception) {
        if ("Unauthorized".equals(exception.getMessage()) || "User not found".equals(exception.getMessage())) {
            return 401;
        }
        if ("Conversation not found".equals(exception.getMessage())) {
            return 404;
        }
        return 400;
    }
}
