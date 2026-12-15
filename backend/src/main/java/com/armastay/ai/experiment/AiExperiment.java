package com.armastay.ai.experiment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Holder for the research switch and the last-turn trace of each conversation.
 * With ai.experiment.mode=off (default) every method returns immediately and nothing is stored.
 * The mode can be changed at runtime only if the application was started with a mode other than off.
 */
@Component
public class AiExperiment {

    private static final Logger log = LoggerFactory.getLogger(AiExperiment.class);
    private static final int MAX_TRACED_CONVERSATIONS = 2000;

    private final ObjectMapper objectMapper;
    private final boolean switchAllowed;
    private volatile ExperimentMode mode;
    private final ConcurrentHashMap<Long, Map<String, Object>> lastTurn = new ConcurrentHashMap<>();

    public AiExperiment(ObjectMapper objectMapper, @Value("${ai.experiment.mode:off}") String initialMode) {
        this.objectMapper = objectMapper;
        this.mode = ExperimentMode.parse(initialMode);
        this.switchAllowed = this.mode != ExperimentMode.OFF;
        if (switchAllowed) {
            log.warn("AI experiment mode is active: {}. This is for research runs only.", mode);
        }
    }

    public static AiExperiment disabled() {
        return new AiExperiment(new ObjectMapper(), "off");
    }

    public ExperimentMode mode() {
        return mode;
    }

    public boolean switchAllowed() {
        return switchAllowed;
    }

    public boolean setMode(ExperimentMode newMode) {
        if (!switchAllowed || newMode == null) {
            return false;
        }
        this.mode = newMode;
        return true;
    }

    public boolean tracing() {
        return mode != ExperimentMode.OFF;
    }

    public Map<String, Object> lastTurn(Long conversationId) {
        return conversationId == null ? null : lastTurn.get(conversationId);
    }

    public void beginTurn(Long conversationId) {
        if (!tracing() || conversationId == null) {
            return;
        }
        if (lastTurn.size() > MAX_TRACED_CONVERSATIONS) {
            lastTurn.clear();
        }
        Map<String, Object> turn = new LinkedHashMap<>();
        turn.put("mode", mode.name());
        turn.put("path", null);
        turn.put("llmCalls", 0);
        turn.put("tools", new ArrayList<Map<String, Object>>());
        lastTurn.put(conversationId, turn);
    }

    public void path(Long conversationId, String path) {
        Map<String, Object> turn = turn(conversationId);
        if (turn != null && turn.get("path") == null) {
            turn.put("path", path);
        }
    }

    public void forcePath(Long conversationId, String path) {
        Map<String, Object> turn = turn(conversationId);
        if (turn != null) {
            turn.put("path", path);
        }
    }

    /** Which path produced the search filters (intent_llm / intent_regex_fallback / intent_regex) and how long extraction took. */
    public void intent(Long conversationId, String source, long extractionMs) {
        Map<String, Object> turn = turn(conversationId);
        if (turn != null) {
            turn.put("intent", source);
            turn.put("intentMs", extractionMs);
        }
    }

    public void llmCall(Long conversationId) {
        Map<String, Object> turn = turn(conversationId);
        if (turn != null) {
            turn.put("llmCalls", ((Integer) turn.get("llmCalls")) + 1);
        }
    }

    public void endTurn(Long conversationId, long durationMs, String reply) {
        Map<String, Object> turn = turn(conversationId);
        if (turn != null) {
            turn.put("durationMs", durationMs);
            turn.put("reply", reply);
        }
    }

    /** Records one executed search: the arguments the tool really received and a compact view of its rooms. */
    @SuppressWarnings("unchecked")
    public void tool(Long conversationId, String toolName, Object arguments, String resultJson) {
        Map<String, Object> turn = turn(conversationId);
        if (turn == null) {
            return;
        }
        try {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("tool", toolName);
            entry.put("arguments", arguments instanceof String text
                    ? objectMapper.readValue(text, Map.class) : arguments);
            JsonNode root = objectMapper.readTree(resultJson == null ? "{}" : resultJson);
            entry.put("success", root.path("success").asBoolean(false));
            JsonNode data = root.path("data");
            entry.put("count", data.path("count").asInt(0));
            entry.put("totalCount", data.path("totalCount").asLong(data.path("count").asLong(0)));
            entry.put("fallbackSearch", data.path("fallbackSearch").asBoolean(false));
            entry.put("rooms", compactRooms(data.path("rooms")));
            for (String key : List.of("excludedContradicted", "relaxation")) {
                if (data.has(key)) {
                    entry.put(key, objectMapper.convertValue(data.get(key), Object.class));
                }
            }
            ((List<Map<String, Object>>) turn.get("tools")).add(entry);
        } catch (Exception exception) {
            log.debug("Experiment trace skipped a tool result", exception);
        }
    }

    /** Records a page served from saved results (no database query). */
    @SuppressWarnings("unchecked")
    public void page(Long conversationId, List<?> pageRooms, Object totalCount) {
        Map<String, Object> turn = turn(conversationId);
        if (turn == null) {
            return;
        }
        try {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("tool", "saved-results-page");
            entry.put("arguments", Map.of());
            entry.put("success", true);
            entry.put("count", pageRooms.size());
            entry.put("totalCount", totalCount);
            entry.put("rooms", compactRooms(objectMapper.valueToTree(pageRooms)));
            ((List<Map<String, Object>>) turn.get("tools")).add(entry);
        } catch (Exception exception) {
            log.debug("Experiment trace skipped a page", exception);
        }
    }

    private List<Map<String, Object>> compactRooms(JsonNode rooms) {
        List<Map<String, Object>> out = new ArrayList<>();
        if (rooms != null && rooms.isArray()) {
            for (JsonNode room : rooms) {
                Map<String, Object> item = new LinkedHashMap<>();
                for (String key : List.of("id", "roomType", "propertyKind", "apartmentRooms",
                        "roomPrice", "city", "avgRating", "reviewCount",
                        // CON-6: to check every number of an explanation against the data of its own card
                        "evidence", "honestyFlags", "priceFairness")) {
                    if (room.has(key) && !room.get(key).isNull()) {
                        item.put(key, objectMapper.convertValue(room.get(key), Object.class));
                    }
                }
                out.add(item);
            }
        }
        return out;
    }

    private Map<String, Object> turn(Long conversationId) {
        return tracing() && conversationId != null ? lastTurn.get(conversationId) : null;
    }
}
