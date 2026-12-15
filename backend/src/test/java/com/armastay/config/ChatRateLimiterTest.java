package com.armastay.config;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ChatRateLimiterTest {

    private ChatRateLimiter chatRateLimiter;
    private ChatRateLimitProperties properties;

    @BeforeEach
    void setUp() {
        chatRateLimiter = new ChatRateLimiter();
        properties = new ChatRateLimitProperties();
        properties.setMaxMessagesPerMinute(2);
        properties.setMaxMessagesPerHour(3);
    }

    @Test
    void tryAcquire_allowsUntilMinuteLimit() {
        assertTrue(chatRateLimiter.tryAcquire("user:a", properties).isAllowed());
        assertTrue(chatRateLimiter.tryAcquire("user:a", properties).isAllowed());

        ChatRateLimiter.RateLimitDecision denied = chatRateLimiter.tryAcquire("user:a", properties);
        assertFalse(denied.isAllowed());
        assertTrue(denied.getRetryAfterSeconds() >= 1);
        assertTrue(denied.getMessage().toLowerCase().contains("minute"));
    }

    @Test
    void tryAcquire_isIsolatedPerKey() {
        assertTrue(chatRateLimiter.tryAcquire("user:a", properties).isAllowed());
        assertTrue(chatRateLimiter.tryAcquire("user:a", properties).isAllowed());
        assertFalse(chatRateLimiter.tryAcquire("user:a", properties).isAllowed());
        assertTrue(chatRateLimiter.tryAcquire("user:b", properties).isAllowed());
    }

    @Test
    void tryAcquire_allowsWhenLimitsDisabled() {
        properties.setMaxMessagesPerMinute(0);
        properties.setMaxMessagesPerHour(0);

        for (int i = 0; i < 20; i++) {
            assertTrue(chatRateLimiter.tryAcquire("user:a", properties).isAllowed());
        }
    }
}
