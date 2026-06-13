package com.az.gitember.service;

import java.time.Instant;

/**
 * Immutable record of a single model invocation, used for performance tracking.
 */
public class ModelCallRecord {

    private final Instant timestamp;
    private final String modelConfigId;
    private final ModelScenario scenario;
    private final long latencyMs;
    private final int promptChars;
    private final int responseChars;
    private final boolean success;
    private final String errorMessage;

    public ModelCallRecord(String modelConfigId,
                           ModelScenario scenario,
                           long latencyMs,
                           int promptChars,
                           int responseChars,
                           boolean success,
                           String errorMessage) {
        this.timestamp = Instant.now();
        this.modelConfigId = modelConfigId;
        this.scenario = scenario;
        this.latencyMs = latencyMs;
        this.promptChars = promptChars;
        this.responseChars = responseChars;
        this.success = success;
        this.errorMessage = errorMessage;
    }

    public Instant getTimestamp() { return timestamp; }
    public String getModelConfigId() { return modelConfigId; }
    public ModelScenario getScenario() { return scenario; }
    public long getLatencyMs() { return latencyMs; }
    public int getPromptChars() { return promptChars; }
    public int getResponseChars() { return responseChars; }
    public boolean isSuccess() { return success; }
    public String getErrorMessage() { return errorMessage; }

    /** Rough token estimate: ~4 chars/token for English text. */
    public long getEstimatedPromptTokens() {
        return Math.max(1L, promptChars / 4);
    }

    public long getEstimatedResponseTokens() {
        return Math.max(1L, responseChars / 4);
    }

    public long getEstimatedTotalTokens() {
        return getEstimatedPromptTokens() + getEstimatedResponseTokens();
    }
}
