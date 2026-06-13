package com.az.gitember.service;

/**
 * Enumerates the different usage scenarios for Ollama models within Gitember.
 * Each scenario can be bound to a different model to optimize for task-specific
 * requirements (speed vs. quality, context-window size, reasoning capability).
 */
public enum ModelScenario {

    /** Diff description generation – summarises unified diffs into human-readable change summaries. */
    DIFF_DESCRIPTION("Diff Description",
            "Generates human-readable summaries of unified diffs",
            "llama3.2",
            5),

    /** Secret/leak detection – scans source files for hardcoded credentials and sensitive data. */
    SECRET_DETECTION("Secret Detection",
            "Scans source files for hardcoded secrets, API keys, credentials",
            "llama3.2",
            3),

    /** Code review – analyses code changes for quality, bugs, best-practice violations. */
    CODE_REVIEW("Code Review",
            "Analyses code changes for quality issues, bugs, and best practices",
            "llama3.2",
            5);

    private final String displayName;
    private final String description;
    private final String defaultModelName;
    private final int defaultTimeoutMinutes;

    ModelScenario(String displayName, String description, String defaultModelName, int defaultTimeoutMinutes) {
        this.displayName = displayName;
        this.description = description;
        this.defaultModelName = defaultModelName;
        this.defaultTimeoutMinutes = defaultTimeoutMinutes;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getDescription() {
        return description;
    }

    public String getDefaultModelName() {
        return defaultModelName;
    }

    public int getDefaultTimeoutMinutes() {
        return defaultTimeoutMinutes;
    }
}
