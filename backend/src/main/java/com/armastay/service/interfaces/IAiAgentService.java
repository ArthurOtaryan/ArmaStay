package com.armastay.service.interfaces;

import com.armastay.dto.Response;

import java.util.function.Consumer;

public interface IAiAgentService {

    Response processUserMessage(String userEmail, Long conversationId, String userContent);

    Response processUserMessage(String userEmail, Long conversationId, String userContent, Consumer<String> onDelta);
}
