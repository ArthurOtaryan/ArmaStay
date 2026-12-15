package com.armastay.ai.config;

import com.armastay.ai.config.AiProperties;
import com.armastay.ai.config.ResponseLanguageMode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AiPropertiesTest {

    @Test
    void isConfigured_returnsFalseWhenApiKeyMissing() {
        AiProperties properties = new AiProperties();
        properties.getOpenai().setApiKey("");

        assertFalse(properties.isConfigured());
    }

    @Test
    void isConfigured_returnsTrueWhenApiKeyPresent() {
        AiProperties properties = new AiProperties();
        properties.getOpenai().setApiKey("gsk_test_key");

        assertTrue(properties.isConfigured());
    }

    @Test
    void defaultMinAvgRating_isConfigurable() {
        AiProperties properties = new AiProperties();

        assertEquals(4.0, properties.getDefaultMinAvgRating());
        assertEquals(ResponseLanguageMode.AUTO, properties.getResponseLanguageMode());
    }

    @Test
    void getChatCompletionsUrl_buildsFromBaseUrlAndPath() {
        AiProperties properties = new AiProperties();
        properties.getOpenai().setBaseUrl("https://api.openai.com/v1/");
        properties.getOpenai().setChatCompletionsPath("/chat/completions");

        assertEquals("https://api.openai.com/v1/chat/completions", properties.getChatCompletionsUrl());
    }
}
