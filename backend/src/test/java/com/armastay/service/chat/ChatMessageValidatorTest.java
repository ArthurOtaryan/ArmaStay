package com.armastay.service.chat;

import com.armastay.entity.ChatMessageRole;
import com.armastay.exception.OurException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ChatMessageValidatorTest {

    private final ChatMessageValidator validator = new ChatMessageValidator();

    @Test
    void validateAndNormalizeContent_acceptsValidMessage() {
        String content = validator.validateAndNormalizeContent("  Hello  ");
        assertEquals("Hello", content);
    }

    @Test
    void validateAndNormalizeContent_rejectsBlankMessage() {
        OurException exception = assertThrows(OurException.class,
                () -> validator.validateAndNormalizeContent("   "));
        assertEquals("Message content is required", exception.getMessage());
    }

    @Test
    void normalizePageSize_capsToMax() {
        assertEquals(ChatMessageValidator.MAX_PAGE_SIZE, validator.normalizePageSize(100));
    }

    @Test
    void normalizeContextLimit_capsToMax() {
        assertEquals(ChatMessageValidator.MAX_CONTEXT_MESSAGES, validator.normalizeContextLimit(100));
    }

    @Test
    void validateRole_rejectsNullRole() {
        OurException exception = assertThrows(OurException.class, () -> validator.validateRole(null));
        assertEquals("Message role is required", exception.getMessage());
    }

    @Test
    void validateRole_acceptsUserRole() {
        validator.validateRole(ChatMessageRole.USER);
    }
}
