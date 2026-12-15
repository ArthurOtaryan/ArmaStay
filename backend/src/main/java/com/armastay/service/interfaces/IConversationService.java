package com.armastay.service.interfaces;

import com.armastay.dto.Response;
import com.armastay.entity.ChatMessage;
import com.armastay.entity.ChatMessageRole;
import com.armastay.entity.Conversation;
import com.armastay.entity.User;

import java.util.List;

public interface IConversationService {

    Response createConversation(String userEmail, String title);

    Response getUserConversations(String userEmail);

    Response getConversation(String userEmail, Long conversationId);

    Response deleteConversation(String userEmail, Long conversationId);

    Response getMessages(String userEmail, Long conversationId, Integer page, Integer size);

    ChatMessage addMessage(String userEmail, Long conversationId, ChatMessageRole role, String content, String toolName);

    List<ChatMessage> getRecentMessagesForContext(Conversation conversation, int limit);

    Conversation requireOwnedConversation(String userEmail, Long conversationId);
}
