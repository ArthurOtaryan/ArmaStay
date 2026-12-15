package com.armastay.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LlmConcurrencyLimiterTest {

    @Test
    void tryAcquire_rejectsWhenPermitsExhausted() {
        ChatRateLimitProperties properties = new ChatRateLimitProperties();
        properties.setMaxConcurrentLlmCalls(1);
        LlmConcurrencyLimiter limiter = new LlmConcurrencyLimiter(properties);

        assertTrue(limiter.tryAcquire());
        assertFalse(limiter.tryAcquire());

        limiter.release();
        assertTrue(limiter.tryAcquire());
        limiter.release();
    }

    @Test
    void tryAcquire_alwaysAllowsWhenDisabled() {
        ChatRateLimitProperties properties = new ChatRateLimitProperties();
        properties.setMaxConcurrentLlmCalls(0);
        LlmConcurrencyLimiter limiter = new LlmConcurrencyLimiter(properties);

        assertTrue(limiter.tryAcquire());
        assertTrue(limiter.tryAcquire());
    }
}
