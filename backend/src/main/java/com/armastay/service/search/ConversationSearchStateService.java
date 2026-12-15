package com.armastay.service.search;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.entity.Conversation;
import com.armastay.repository.ConversationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

@Service
public class ConversationSearchStateService {
    /** Stay well under the 65 535-byte TEXT limit; Armenian/Russian text is 2 bytes per char. */
    static final int MAX_STATE_CHARS = 28_000;

    private final ObjectMapper objectMapper;
    private final ConversationRepository conversationRepository;

    public ConversationSearchStateService(ObjectMapper objectMapper, ConversationRepository conversationRepository) {
        this.objectMapper = objectMapper;
        this.conversationRepository = conversationRepository;
    }

    public Map<String, Object> current(Conversation conversation) {
        return ConversationSearchState.read(objectMapper, conversation.getSearchState());
    }

    @Transactional
    public Map<String, Object> mergeAndPersist(Conversation conversation, Map<String, Object> incoming) {
        if (conversation == null || conversation.getId() == null) {
            throw new IllegalArgumentException("Conversation is required");
        }

        /*
         * The agent keeps a conversation snapshot while tool calls execute.
         * Reload the row in this transaction so @Version is based on the
         * current database value rather than that potentially stale snapshot.
         */
        Conversation managedConversation = conversationRepository.findById(conversation.getId())
                .orElseThrow(() -> new NoSuchElementException("Conversation not found"));
        Map<String, Object> merged = ConversationSearchState.merge(
                current(managedConversation), incoming);
        managedConversation.setSearchState(ConversationSearchState.write(objectMapper, merged));
        managedConversation.touch();
        conversationRepository.saveAndFlush(managedConversation);
        return merged;
    }

    public Map<String, Object> merge(Map<String, Object> current, Map<String, Object> incoming) {
        return ConversationSearchState.merge(current, incoming);
    }

    @Transactional
    public Map<String, Object> recordResults(
            Conversation conversation,
            List<?> results,
            long totalCount,
            int pageSize
    ) {
        if (conversation == null || conversation.getId() == null) {
            throw new IllegalArgumentException("Conversation is required");
        }
        Conversation managedConversation = conversationRepository.findById(conversation.getId())
                .orElseThrow(() -> new NoSuchElementException("Conversation not found"));
        Map<String, Object> state = ConversationSearchState.recordResults(
                current(managedConversation), results, totalCount, pageSize);
        String json = ConversationSearchState.write(objectMapper, state);
        // search_state is a TEXT column (64 KB). Long descriptions can overflow it: keep fewer cards.
        while (json.length() > MAX_STATE_CHARS && state.get("results") instanceof List<?> saved && saved.size() > pageSize) {
            state.put("results", new java.util.ArrayList<>(saved.subList(0, Math.max(pageSize, saved.size() / 2))));
            json = ConversationSearchState.write(objectMapper, state);
        }
        managedConversation.setSearchState(json);
        managedConversation.touch();
        conversationRepository.saveAndFlush(managedConversation);
        return state;
    }

    @Transactional
    public Map<String, Object> advanceResults(Conversation conversation) {
        if (conversation == null || conversation.getId() == null) {
            throw new IllegalArgumentException("Conversation is required");
        }
        Conversation managedConversation = conversationRepository.findById(conversation.getId())
                .orElseThrow(() -> new NoSuchElementException("Conversation not found"));
        Map<String, Object> state = ConversationSearchState.advance(current(managedConversation));
        managedConversation.setSearchState(ConversationSearchState.write(objectMapper, state));
        managedConversation.touch();
        conversationRepository.saveAndFlush(managedConversation);
        return state;
    }
}
