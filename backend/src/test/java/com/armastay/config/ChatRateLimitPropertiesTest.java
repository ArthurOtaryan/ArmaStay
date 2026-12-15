package com.armastay.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ChatRateLimitPropertiesTest {

    @Test
    void defaultsMatchPlan() {
        ChatRateLimitProperties properties = new ChatRateLimitProperties();

        assertEquals(10, properties.getMaxMessagesPerMinute());
        assertEquals(60, properties.getMaxMessagesPerHour());
        assertEquals(5, properties.getMaxConcurrentLlmCalls());
        assertTrue(properties.isMessageRateLimitEnabled());
        assertTrue(properties.isConcurrencyLimitEnabled());
    }
}
