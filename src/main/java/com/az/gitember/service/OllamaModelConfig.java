package com.az.gitember.service;

import com.fasterxml.jackson.annotation.JsonAutoDetect;

import java.io.Serializable;
import java.util.Objects;

/**
 * Configuration for a single Ollama model, including connection parameters
 * and optional generation tuning (temperature, top-p). Instances are stored
 * in the user settings and keyed by a user-provided id.
 */
@JsonAutoDetect(
        fieldVisibility = JsonAutoDetect.Visibility.ANY,
        getterVisibility = JsonAutoDetect.Visibility.NONE,
        setterVisibility = JsonAutoDetect.Visibility.NONE,
        creatorVisibility = JsonAutoDetect.Visibility.NONE
)
public class OllamaModelConfig implements Serializable, Comparable<OllamaModelConfig> {

    private static final long serialVersionUID = 1L;

    /** Unique id used to reference this config (e.g. "default", "fast-llama", "big-qwen"). */
    private String id;

    /** Human-friendly label shown in the UI. */
    private String displayName;

    /** Ollama model name as used by the CLI, e.g. "llama3.2", "qwen2.5-coder:7b". */
    private String modelName;

    /** Base URL of the Ollama server, typically {@code http://localhost:11434}. */
    private String baseUrl = OllamaManager.BASE_URL;

    /** Request timeout in minutes. */
    private int timeoutMinutes = 3;

    /** Sampling temperature (0.0 deterministic … 1.0 creative). Default –1 means "use model default". */
    private double temperature = -1.0;

    /** Optional notes / free-text description. */
    private String notes;

    public OllamaModelConfig() {}

    public OllamaModelConfig(String id, String displayName, String modelName) {
        this.id = id;
        this.displayName = displayName;
        this.modelName = modelName;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getDisplayName() {
        return displayName != null && !displayName.isBlank() ? displayName : modelName;
    }
    public void setDisplayName(String displayName) { this.displayName = displayName; }

    public String getModelName() { return modelName; }
    public void setModelName(String modelName) { this.modelName = modelName; }

    public String getBaseUrl() { return baseUrl != null ? baseUrl : OllamaManager.BASE_URL; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }

    public int getTimeoutMinutes() { return timeoutMinutes > 0 ? timeoutMinutes : 3; }
    public void setTimeoutMinutes(int timeoutMinutes) { this.timeoutMinutes = timeoutMinutes; }

    public double getTemperature() { return temperature; }
    public void setTemperature(double temperature) { this.temperature = temperature; }

    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }

    /** Returns a cache key that changes whenever the connection/model parameters change. */
    public String cacheKey() {
        return getBaseUrl() + "|" + getModelName() + "|" + getTimeoutMinutes() + "|" + temperature;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof OllamaModelConfig that)) return false;
        return timeoutMinutes == that.timeoutMinutes
                && Double.compare(that.temperature, temperature) == 0
                && Objects.equals(id, that.id)
                && Objects.equals(displayName, that.displayName)
                && Objects.equals(modelName, that.modelName)
                && Objects.equals(baseUrl, that.baseUrl);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, displayName, modelName, baseUrl, timeoutMinutes, temperature);
    }

    @Override
    public int compareTo(OllamaModelConfig o) {
        String a = id == null ? "" : id;
        String b = o.id == null ? "" : o.id;
        return a.compareTo(b);
    }

    @Override
    public String toString() {
        return getDisplayName() + " (" + modelName + ")";
    }
}
