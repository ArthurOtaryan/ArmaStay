package com.armastay.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "ai")
public class ChatRateLimitProperties {

    private int maxMessagesPerMinute = 10;
    private int maxMessagesPerHour = 60;
    private int maxConcurrentLlmCalls = 5;

    public boolean isMessageRateLimitEnabled() {
        return maxMessagesPerMinute > 0 || maxMessagesPerHour > 0;
    }

    public boolean isConcurrencyLimitEnabled() {
        return maxConcurrentLlmCalls > 0;
    }
}
