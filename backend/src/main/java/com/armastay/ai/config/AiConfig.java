package com.armastay.ai.config;

import com.armastay.config.JwtProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

@Configuration
@EnableConfigurationProperties({AiProperties.class, JwtProperties.class})
public class AiConfig {

    private static final Logger log = LoggerFactory.getLogger(AiConfig.class);

    @Bean(name = "llmRestTemplate")
    public RestTemplate llmRestTemplate(AiProperties aiProperties) {
        if (aiProperties.isConfigured()) {
            log.info("AI chat enabled, model={}, keyLength={}",
                    aiProperties.getOpenai().getModel(),
                    aiProperties.getOpenai().getApiKey().trim().length());
        } else {
            log.warn("AI chat disabled: set ai.openai.api-key (dummy 'ollama' for local Ollama) and restart");
        }
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(aiProperties.getConnectTimeoutMs()))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofMillis(aiProperties.getReadTimeoutMs()));
        return new RestTemplate(requestFactory);
    }

    @Bean(name = "chatReplyExecutor")
    public Executor chatReplyExecutor() {
        return new ThreadPoolExecutor(
                2,
                8,
                30,
                TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(24),
                runnable -> {
                    Thread thread = new Thread(runnable, "chat-reply");
                    thread.setDaemon(true);
                    return thread;
                },
                new ThreadPoolExecutor.AbortPolicy()
        );
    }
}
