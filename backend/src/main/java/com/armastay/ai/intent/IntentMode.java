package com.armastay.ai.intent;

import java.util.Locale;

/**
 * How a chat message becomes search filters (ai.intent.mode).
 * REGEX: the rule-based fast path only. STRUCTURED: LLM extraction only.
 * HYBRID (default): LLM extraction first, the rules when it fails or finds nothing.
 */
public enum IntentMode {
    REGEX,
    STRUCTURED,
    HYBRID;

    public static IntentMode parse(String value) {
        if (value == null || value.isBlank()) {
            return HYBRID;
        }
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return HYBRID;
        }
    }
}
