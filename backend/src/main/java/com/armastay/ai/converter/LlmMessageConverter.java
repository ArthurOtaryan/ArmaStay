package com.armastay.ai.converter;

import com.armastay.ai.client.LlmMessage;
import com.armastay.ai.prompt.AiSystemPromptProvider;
import com.armastay.ai.support.QueryLanguage;
import com.armastay.ai.support.StayDateRangeResolver;
import com.armastay.entity.ChatMessage;
import com.armastay.entity.ChatMessageRole;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class LlmMessageConverter {

    private static final int MAX_PREVIOUS_TOOL_MESSAGES = 2;
    private static final int MAX_TOOL_FACT_CHARS = 900;

    @Autowired
    private AiSystemPromptProvider aiSystemPromptProvider;

    @Autowired
    private StayDateRangeResolver stayDateRangeResolver;

    public List<LlmMessage> toLlmMessages(List<ChatMessage> conversationMessages) {
        List<LlmMessage> messages = new ArrayList<>();
        messages.add(LlmMessage.system(aiSystemPromptProvider.getCompactSystemPrompt(detectLanguage(conversationMessages))));

        String previousToolFacts = buildPreviousToolFacts(conversationMessages);
        if (!previousToolFacts.isBlank()) {
            messages.add(LlmMessage.system(
                    "Previous tool results from this conversation (facts only — continue the prior request; "
                            + "do not invent rooms beyond these facts):\n"
                            + previousToolFacts
            ));
        }

        int lastUserIndex = -1;
        for (int index = conversationMessages.size() - 1; index >= 0; index--) {
            ChatMessage message = conversationMessages.get(index);
            if (message != null && message.getRole() == ChatMessageRole.USER) {
                lastUserIndex = index;
                break;
            }
        }

        for (int index = 0; index < conversationMessages.size(); index++) {
            ChatMessage message = conversationMessages.get(index);
            if (message.getRole() == ChatMessageRole.USER) {
                String content = index == lastUserIndex
                        ? enrichUserContent(message.getContent())
                        : message.getContent();
                messages.add(LlmMessage.user(content));
            } else if (message.getRole() == ChatMessageRole.ASSISTANT) {
                messages.add(LlmMessage.assistant(message.getContent()));
            }
        }

        return messages;
    }

    private String enrichUserContent(String content) {
        if (content == null || content.isBlank()) {
            return content;
        }
        return stayDateRangeResolver.hintFor(content)
                .map(hint -> content + "\n\n" + hint)
                .orElse(content);
    }

    private String buildPreviousToolFacts(List<ChatMessage> conversationMessages) {
        if (conversationMessages == null || conversationMessages.isEmpty()) {
            return "";
        }

        List<ChatMessage> toolMessages = new ArrayList<>();
        for (ChatMessage message : conversationMessages) {
            if (message.getRole() == ChatMessageRole.TOOL
                    && message.getContent() != null
                    && !message.getContent().isBlank()) {
                toolMessages.add(message);
            }
        }
        if (toolMessages.isEmpty()) {
            return "";
        }

        int fromIndex = Math.max(0, toolMessages.size() - MAX_PREVIOUS_TOOL_MESSAGES);
        List<ChatMessage> recent = toolMessages.subList(fromIndex, toolMessages.size());

        StringBuilder builder = new StringBuilder();
        for (ChatMessage toolMessage : recent) {
            if (!builder.isEmpty()) {
                builder.append("\n---\n");
            }
            String name = toolMessage.getToolName() != null ? toolMessage.getToolName() : "tool";
            builder.append(name).append(": ").append(truncate(toolMessage.getContent(), MAX_TOOL_FACT_CHARS));
        }
        return builder.toString();
    }

    private QueryLanguage detectLanguage(List<ChatMessage> conversationMessages) {
        if (conversationMessages == null) {
            return QueryLanguage.EN;
        }
        for (int index = conversationMessages.size() - 1; index >= 0; index--) {
            ChatMessage message = conversationMessages.get(index);
            if (message != null && message.getRole() == ChatMessageRole.USER) {
                return QueryLanguage.detect(message.getContent());
            }
        }
        return QueryLanguage.EN;
    }

    private String truncate(String content, int maxChars) {
        if (content.length() <= maxChars) {
            return content;
        }
        return content.substring(0, maxChars) + "...";
    }
}
