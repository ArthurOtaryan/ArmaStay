package com.armastay.ai.tools;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class RoomChatLinkAppender {

    public static final String PAGE_PREFIX = "/room-details-book/";
    private static final Pattern PAGE_PATH = Pattern.compile("\"pagePath\"\\s*:\\s*\"(/room-details-book/\\d+)\"");

    private RoomChatLinkAppender() {
    }

    public static String pagePath(Long roomId) {
        if (roomId == null) {
            return null;
        }
        return PAGE_PREFIX + roomId;
    }

    public static String appendMissingLinks(String assistantText, List<String> toolJsonResults) {
        Set<String> paths = extractPagePaths(toolJsonResults);
        if (paths.isEmpty()) {
            return assistantText;
        }

        String text = assistantText == null ? "" : assistantText.trim();
        List<String> missing = new ArrayList<>();
        for (String path : paths) {
            if (!text.contains(path)) {
                missing.add(path);
            }
        }
        if (missing.isEmpty()) {
            return text;
        }

        StringBuilder builder = new StringBuilder(text);
        builder.append("\n");
        for (String path : missing) {
            builder.append("\n[Open room](").append(path).append(")");
        }
        return builder.toString();
    }

    static Set<String> extractPagePaths(List<String> toolJsonResults) {
        Set<String> paths = new LinkedHashSet<>();
        if (toolJsonResults == null) {
            return paths;
        }
        for (String json : toolJsonResults) {
            if (json == null || json.isBlank()) {
                continue;
            }
            Matcher matcher = PAGE_PATH.matcher(json);
            while (matcher.find()) {
                paths.add(matcher.group(1));
            }
        }
        return paths;
    }
}
