package com.armastay.service.chat;

import com.armastay.entity.ChatMessageRole;
import com.armastay.exception.OurException;
import org.springframework.stereotype.Component;

@Component
public class ChatMessageValidator {

    public static final int MAX_MESSAGE_LENGTH = 2000;
    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 50;
    public static final int MAX_CONTEXT_MESSAGES = 8;

    public String validateAndNormalizeContent(String content) {
        if (content == null || content.isBlank()) {
            throw new OurException("Message content is required", 400);
        }

        String trimmed = content.trim();
        if (trimmed.length() > MAX_MESSAGE_LENGTH) {
            throw new OurException("Message content must not exceed " + MAX_MESSAGE_LENGTH + " characters", 400);
        }
        return trimmed;
    }

    public int normalizePage(Integer page) {
        if (page == null || page < 0) {
            return 0;
        }
        return page;
    }

    public int normalizePageSize(Integer size) {
        if (size == null || size < 1) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(size, MAX_PAGE_SIZE);
    }

    public int normalizeContextLimit(Integer limit) {
        if (limit == null || limit < 1) {
            return MAX_CONTEXT_MESSAGES;
        }
        return Math.min(limit, MAX_CONTEXT_MESSAGES);
    }

    public void validateRole(ChatMessageRole role) {
        if (role == null) {
            throw new OurException("Message role is required", 400);
        }
    }
}
