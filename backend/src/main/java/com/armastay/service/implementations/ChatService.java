package com.armastay.service.implementations;

import com.armastay.dto.CreateConversationRequest;
import com.armastay.dto.Response;
import com.armastay.dto.SendChatMessageRequest;
import com.armastay.exception.OurException;
import com.armastay.service.interfaces.IAiAgentService;
import com.armastay.service.interfaces.IChatService;
import com.armastay.service.interfaces.IConversationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.function.Consumer;

@Service
public class ChatService implements IChatService {

    @Autowired
    private IConversationService conversationService;

    @Autowired
    private IAiAgentService aiAgentService;

    @Override
    public Response createConversation(String userEmail, CreateConversationRequest request) {
        String title = request != null ? request.getTitle() : null;
        return conversationService.createConversation(userEmail, title);
    }

    @Override
    public Response getUserConversations(String userEmail) {
        return conversationService.getUserConversations(userEmail);
    }

    @Override
    public Response getConversation(String userEmail, Long conversationId) {
        return conversationService.getConversation(userEmail, conversationId);
    }

    @Override
    public Response deleteConversation(String userEmail, Long conversationId) {
        return conversationService.deleteConversation(userEmail, conversationId);
    }

    @Override
    public Response getMessages(String userEmail, Long conversationId, Integer page, Integer size) {
        return conversationService.getMessages(userEmail, conversationId, page, size);
    }

    @Override
    public Response sendMessage(String userEmail, Long conversationId, SendChatMessageRequest request) {
        if (request == null || request.getContent() == null) {
            Response response = new Response();
            response.setStatusCode(400);
            response.setMessage("Message content is required");
            return response;
        }
        return sendMessage(userEmail, conversationId, request, null);
    }

    @Override
    public Response sendMessage(String userEmail, Long conversationId, SendChatMessageRequest request, Consumer<String> onDelta) {
        if (request == null || request.getContent() == null) {
            Response response = new Response();
            response.setStatusCode(400);
            response.setMessage("Message content is required");
            return response;
        }
        return aiAgentService.processUserMessage(userEmail, conversationId, request.getContent(), onDelta);
    }
}
