package com.armastay.ai.experiment;

/** Research-only switch. OFF is the production behaviour; every other value exists for the thesis experiment. */
public enum ExperimentMode {
    /** Normal behaviour, nothing is recorded. */
    OFF,
    /** Normal behaviour (configuration D) plus a per-turn trace. */
    TRACE,
    /** Configuration A: model only, no saved search state, no rules. */
    LLM_ONLY,
    /** Configuration B: deterministic rules and saved state only, the model is never called. */
    RULES_ONLY;

    public static ExperimentMode parse(String value) {
        if (value == null) {
            return OFF;
        }
        String normalized = value.trim().toUpperCase(java.util.Locale.ROOT).replace('-', '_');
        for (ExperimentMode mode : values()) {
            if (mode.name().equals(normalized)) {
                return mode;
            }
        }
        return OFF;
    }
}
