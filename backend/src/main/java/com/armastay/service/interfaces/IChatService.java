package com.armastay.service.interfaces;

import com.armastay.dto.CreateConversationRequest;
import com.armastay.dto.Response;
import com.armastay.dto.SendChatMessageRequest;

import java.util.function.Consumer;

public interface IChatService {

    Response createConversation(String userEmail, CreateConversationRequest request);

    Response getUserConversations(String userEmail);

    Response getConversation(String userEmail, Long conversationId);

    Response deleteConversation(String userEmail, Long conversationId);

    Response getMessages(String userEmail, Long conversationId, Integer page, Integer size);

    Response sendMessage(String userEmail, Long conversationId, SendChatMessageRequest request);

    Response sendMessage(String userEmail, Long conversationId, SendChatMessageRequest request, Consumer<String> onDelta);
}
