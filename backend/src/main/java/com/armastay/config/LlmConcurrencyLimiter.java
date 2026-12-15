package com.armastay.config;

import org.springframework.stereotype.Component;

import java.util.concurrent.Semaphore;

@Component
public class LlmConcurrencyLimiter {

    private final ChatRateLimitProperties properties;
    private final Semaphore semaphore;

    public LlmConcurrencyLimiter(ChatRateLimitProperties properties) {
        this.properties = properties;
        int permits = Math.max(1, properties.getMaxConcurrentLlmCalls());
        this.semaphore = new Semaphore(permits, true);
    }

    public boolean tryAcquire() {
        if (!properties.isConcurrencyLimitEnabled()) {
            return true;
        }
        return semaphore.tryAcquire();
    }

    public void release() {
        if (!properties.isConcurrencyLimitEnabled()) {
            return;
        }
        semaphore.release();
    }
}
