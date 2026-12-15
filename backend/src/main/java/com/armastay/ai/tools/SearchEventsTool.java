package com.armastay.ai.tools;

import com.armastay.ai.client.AiToolNames;
import com.armastay.entity.Event;
import com.armastay.events.EventFinder;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Chat tool: approved, upcoming events in Armenia. The id it returns goes to the room searches as nearEventId.
 */
@Component
public class SearchEventsTool implements AiTool {

    static final int MAX_EVENTS = 8;

    private final EventFinder eventFinder;

    public SearchEventsTool(EventFinder eventFinder) {
        this.eventFinder = eventFinder;
    }

    @Override
    public String getName() {
        return AiToolNames.SEARCH_EVENTS;
    }

    @Override
    public AiToolResult execute(Map<String, Object> arguments) {
        try {
            LocalDate from = date(arguments.get("dateFrom"));
            LocalDate to = date(arguments.get("dateTo"));
            List<Event> events = eventFinder.search(text(arguments.get("query")), text(arguments.get("city")), from, to);
            List<Map<String, Object>> rows = events.stream().limit(MAX_EVENTS).map(SearchEventsTool::row).toList();
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("events", rows);
            data.put("count", rows.size());
            data.put("totalCount", events.size());
            return AiToolResult.success(getName(), "successful", data);
        } catch (IllegalArgumentException exception) {
            return AiToolResult.failure(getName(), exception.getMessage());
        } catch (Exception exception) {
            return AiToolResult.failure(getName(), "Failed to search events", "SERVICE_ERROR");
        }
    }

    static Map<String, Object> row(Event event) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", event.getId());
        row.put("title", event.getTitle());
        row.put("category", event.getCategory() == null ? null : event.getCategory().name());
        row.put("startsOn", event.getStartsOn().toString());
        row.put("endsOn", event.getEndsOn().toString());
        row.put("city", event.getCity());
        row.put("venueName", event.getVenueName());
        row.put("sourceName", event.getSourceName());
        row.put("sourceUrl", event.getSourceUrl());
        row.put("demo", event.isDemo());
        if (event.getStatus() == com.armastay.entity.EventStatus.RESCHEDULED) {
            row.put("rescheduled", true);
            row.put("previousStartsOn", event.getOriginalStartsOn() == null ? null : event.getOriginalStartsOn().toString());
        }
        return row;
    }

    private static String text(Object value) {
        return value == null || value.toString().isBlank() ? null : value.toString().trim();
    }

    private static LocalDate date(Object value) {
        String text = text(value);
        if (text == null) {
            return null;
        }
        try {
            return LocalDate.parse(text);
        } catch (Exception exception) {
            throw new IllegalArgumentException("Dates must be YYYY-MM-DD");
        }
    }
}
