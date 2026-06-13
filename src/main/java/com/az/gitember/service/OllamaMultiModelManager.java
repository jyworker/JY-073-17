package com.az.gitember.service;

import com.az.gitember.data.Settings;
import dev.langchain4j.model.ollama.OllamaChatModel;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Central manager for multi-model Ollama orchestration.
 *
 * <p>Responsibilities:</p>
 * <ul>
 *   <li><b>Model registry</b> – stores all configured {@link OllamaModelConfig} instances.</li>
 *   <li><b>Scenario binding</b> – maps each {@link ModelScenario} to a specific model-config id,
 *       allowing users to assign different models to different tasks.</li>
 *   <li><b>Instance caching</b> – reuses {@link OllamaChatModel} instances keyed by their
 *       connection parameters; supports hot-swapping by clearing the cache.</li>
 *   <li><b>Performance tracking</b> – records every call via {@link ModelCallRecord} and
 *       exposes rolling {@link ModelPerfStats} per model-config.</li>
 *   <li><b>Comparison reports</b> – produces side-by-side performance comparisons
 *       (latency, tokens, success rate) across all configured models.</li>
 * </ul>
 *
 * <p>All mutating operations are thread-safe. The singleton is obtained via
 * {@link #getInstance()}.</p>
 */
public class OllamaMultiModelManager {

    private static final Logger log = Logger.getLogger(OllamaMultiModelManager.class.getName());

    private static final OllamaMultiModelManager INSTANCE = new OllamaMultiModelManager();

    public static OllamaMultiModelManager getInstance() {
        return INSTANCE;
    }

    // ── Registry ─────────────────────────────────────────────────────────────

    /** All configured model configs, keyed by their id. */
    private final Map<String, OllamaModelConfig> modelConfigs = new ConcurrentHashMap<>();

    /** Scenario → model-config id binding. */
    private final Map<ModelScenario, String> scenarioBindings = new ConcurrentHashMap<>();

    // ── Instance cache ───────────────────────────────────────────────────────

    /** cacheKey() → OllamaChatModel. Evicted when configs change or on explicit reset. */
    private final Map<String, OllamaChatModel> modelInstanceCache = new ConcurrentHashMap<>();

    // ── Performance tracking ─────────────────────────────────────────────────

    /** modelConfigId → stats. */
    private final Map<String, ModelPerfStats> perfStats = new ConcurrentHashMap<>();

    // ── Hot-swap lock ────────────────────────────────────────────────────────

    /** Ensures readers aren't tripped over during a full registry replacement. */
    private final ReentrantReadWriteLock registryLock = new ReentrantReadWriteLock();

    private OllamaMultiModelManager() {
        seedDefaults();
    }

    // =========================================================================
    //  Defaults / seeding
    // =========================================================================

    private void seedDefaults() {
        OllamaModelConfig defaultCfg = new OllamaModelConfig(
                "default", "Default (llama3.2)", "llama3.2");
        registerModelConfig(defaultCfg);
        for (ModelScenario s : ModelScenario.values()) {
            bindScenario(s, "default");
        }
    }

    // =========================================================================
    //  Model config registry
    // =========================================================================

    /** Registers (adds or replaces) a model configuration. */
    public void registerModelConfig(OllamaModelConfig config) {
        if (config == null || config.getId() == null || config.getId().isBlank()) {
            throw new IllegalArgumentException("Model config must have a non-blank id");
        }
        registryLock.writeLock().lock();
        try {
            String oldKey = modelConfigs.containsKey(config.getId())
                    ? modelConfigs.get(config.getId()).cacheKey() : null;
            modelConfigs.put(config.getId(), config);
            if (oldKey != null && !oldKey.equals(config.cacheKey())) {
                modelInstanceCache.remove(oldKey);
            }
        } finally {
            registryLock.writeLock().unlock();
        }
        log.log(Level.FINE, "Registered model config: {0}", config.getId());
    }

    /** Removes a model configuration by id. Any scenario bound to it falls back to "default". */
    public boolean removeModelConfig(String id) {
        if ("default".equals(id)) return false;
        registryLock.writeLock().lock();
        try {
            OllamaModelConfig removed = modelConfigs.remove(id);
            if (removed == null) return false;
            modelInstanceCache.remove(removed.cacheKey());
            perfStats.remove(id);
            for (ModelScenario s : ModelScenario.values()) {
                if (id.equals(scenarioBindings.get(s))) {
                    scenarioBindings.put(s, "default");
                }
            }
            return true;
        } finally {
            registryLock.writeLock().unlock();
        }
    }

    /** Returns an unmodifiable snapshot of all registered model configs. */
    public Map<String, OllamaModelConfig> getAllModelConfigs() {
        registryLock.readLock().lock();
        try {
            return Collections.unmodifiableMap(new LinkedHashMap<>(modelConfigs));
        } finally {
            registryLock.readLock().unlock();
        }
    }

    public OllamaModelConfig getModelConfig(String id) {
        return modelConfigs.get(id);
    }

    // =========================================================================
    //  Scenario binding
    // =========================================================================

    /**
     * Binds a usage scenario to a specific model-config id.
     *
     * @param scenario       the scenario
     * @param modelConfigId  a previously-registered config id
     * @throws IllegalArgumentException if the config id is unknown
     */
    public void bindScenario(ModelScenario scenario, String modelConfigId) {
        if (!modelConfigs.containsKey(modelConfigId)) {
            throw new IllegalArgumentException("Unknown model config id: " + modelConfigId);
        }
        scenarioBindings.put(scenario, modelConfigId);
    }

    /** Returns the model-config id bound to the given scenario (never null). */
    public String getBoundConfigId(ModelScenario scenario) {
        String id = scenarioBindings.get(scenario);
        if (id != null && modelConfigs.containsKey(id)) return id;
        return "default";
    }

    /** Returns the full config currently bound to the given scenario. */
    public OllamaModelConfig getConfigForScenario(ModelScenario scenario) {
        String id = getBoundConfigId(scenario);
        OllamaModelConfig cfg = modelConfigs.get(id);
        if (cfg != null) return cfg;
        OllamaModelConfig fallback = modelConfigs.get("default");
        if (fallback == null) {
            fallback = new OllamaModelConfig("default", "Default",
                    scenario.getDefaultModelName());
            modelConfigs.putIfAbsent("default", fallback);
        }
        scenarioBindings.put(scenario, "default");
        return modelConfigs.get("default");
    }

    /** Returns an unmodifiable view of scenario → config-id bindings. */
    public Map<ModelScenario, String> getAllScenarioBindings() {
        return Collections.unmodifiableMap(new EnumMap<>(scenarioBindings));
    }

    // =========================================================================
    //  Model instance caching & hot swap
    // =========================================================================

    /** Returns (creating or reusing) an {@link OllamaChatModel} for the given config. */
    public OllamaChatModel getOrCreateModel(OllamaModelConfig config) {
        String key = config.cacheKey();
        OllamaChatModel existing = modelInstanceCache.get(key);
        if (existing != null) return existing;
        OllamaChatModel model = buildModel(config);
        OllamaChatModel race = modelInstanceCache.putIfAbsent(key, model);
        return race != null ? race : model;
    }

    /** Convenience: returns the model bound to the scenario. */
    public OllamaChatModel getModelForScenario(ModelScenario scenario) {
        return getOrCreateModel(getConfigForScenario(scenario));
    }

    private OllamaChatModel buildModel(OllamaModelConfig cfg) {
        OllamaChatModel.OllamaChatModelBuilder builder = OllamaChatModel.builder()
                .baseUrl(cfg.getBaseUrl())
                .modelName(cfg.getModelName())
                .timeout(Duration.ofMinutes(cfg.getTimeoutMinutes()));
        if (cfg.getTemperature() >= 0.0) {
            builder.temperature(cfg.getTemperature());
        }
        return builder.build();
    }

    /**
     * <b>Hot swap</b>: atomically replaces the entire registry and scenario bindings,
     * clears the instance cache so subsequent calls build fresh models, and persists
     * everything into the current {@link Settings}.
     *
     * <p>This method is intended to be called when the user clicks "Apply" in the
     * settings dialog. In-flight calls continue to use the model instances they
     * already hold; new calls pick up the new configuration immediately.</p>
     */
    public void applyRegistry(Map<String, OllamaModelConfig> newConfigs,
                              Map<ModelScenario, String> newBindings) {
        Objects.requireNonNull(newConfigs, "newConfigs");
        Objects.requireNonNull(newBindings, "newBindings");
        if (!newConfigs.containsKey("default")) {
            throw new IllegalArgumentException("Registry must contain a 'default' config");
        }

        registryLock.writeLock().lock();
        try {
            modelConfigs.clear();
            modelConfigs.putAll(newConfigs);
            scenarioBindings.clear();
            scenarioBindings.putAll(newBindings);
        } finally {
            registryLock.writeLock().unlock();
        }

        modelInstanceCache.clear();

        persistToSettings();
        log.info("Applied new multi-model registry: " + newConfigs.size()
                + " config(s), cache cleared");
    }

    /** Clears cached model instances so the next call rebuilds them. */
    public void resetModelCache() {
        modelInstanceCache.clear();
        log.info("Ollama model-instance cache cleared");
    }

    // =========================================================================
    //  Generation wrapper with performance tracking
    // =========================================================================

    /**
     * Calls the model bound to the given scenario with performance tracking.
     *
     * @param scenario  the usage scenario (determines which model is used)
     * @param prompt    the prompt text
     * @return the raw model response
     * @throws Exception propagated from the underlying model call
     */
    public String generate(ModelScenario scenario, String prompt) throws Exception {
        OllamaModelConfig cfg = getConfigForScenario(scenario);
        OllamaChatModel model = getOrCreateModel(cfg);

        long start = System.currentTimeMillis();
        int promptChars = prompt == null ? 0 : prompt.length();
        String response = "";
        boolean success = false;
        String error = null;
        try {
            response = model.generate(prompt);
            success = true;
            return response;
        } catch (Exception e) {
            error = e.getClass().getSimpleName() + ": " + e.getMessage();
            throw e;
        } finally {
            long latency = System.currentTimeMillis() - start;
            recordCall(new ModelCallRecord(
                    cfg.getId(),
                    scenario,
                    latency,
                    promptChars,
                    response == null ? 0 : response.length(),
                    success,
                    error
            ));
        }
    }

    // =========================================================================
    //  Performance stats
    // =========================================================================

    private void recordCall(ModelCallRecord call) {
        perfStats.computeIfAbsent(call.getModelConfigId(), ModelPerfStats::new)
                .record(call);
    }

    /** Returns performance stats for the given config id (creates empty stats if missing). */
    public ModelPerfStats getPerfStats(String modelConfigId) {
        return perfStats.computeIfAbsent(modelConfigId, ModelPerfStats::new);
    }

    /** Returns a snapshot of performance stats for all registered models. */
    public Map<String, ModelPerfStats> getAllPerfStats() {
        Map<String, ModelPerfStats> copy = new LinkedHashMap<>();
        for (String id : modelConfigs.keySet()) {
            copy.put(id, perfStats.computeIfAbsent(id, ModelPerfStats::new));
        }
        return Collections.unmodifiableMap(copy);
    }

    /**
     * Returns a human-readable multi-line performance comparison report
     * across all configured models, useful for logs or a diagnostics dialog.
     */
    public String buildPerformanceComparisonReport() {
        StringBuilder sb = new StringBuilder(512);
        sb.append("=== Ollama Model Performance Comparison ===\n\n");
        String fmt = "%-24s %8s %10s %10s %10s %10s %10s %10s\n";
        sb.append(String.format(fmt,
                "Model", "Calls", "Success%", "Avg ms", "P50 ms",
                "P95 ms", "Tok/s", "Avg Tok"));
        sb.append("-".repeat(96)).append('\n');

        List<Map.Entry<String, ModelPerfStats>> entries = new ArrayList<>(getAllPerfStats().entrySet());
        entries.sort(Comparator.comparingLong(e -> -e.getValue().getTotalCalls()));

        for (Map.Entry<String, ModelPerfStats> e : entries) {
            ModelPerfStats s = e.getValue();
            OllamaModelConfig cfg = modelConfigs.get(e.getKey());
            String label = cfg != null ? cfg.getDisplayName() : e.getKey();
            if (label.length() > 22) label = label.substring(0, 22) + "…";
            sb.append(String.format(fmt,
                    label,
                    s.getTotalCalls(),
                    String.format("%.1f%%", s.getSuccessRate() * 100),
                    String.format("%.0f", s.getAverageLatencyMs()),
                    s.getP50LatencyMs(),
                    s.getP95LatencyMs(),
                    String.format("%.1f", s.getAverageTokensPerSecond()),
                    String.format("%.0f", s.getAverageTotalTokens())
            ));
        }
        return sb.toString();
    }

    /** Resets performance statistics for all models. */
    public void resetAllPerfStats() {
        for (ModelPerfStats s : perfStats.values()) s.reset();
        log.info("All model performance statistics reset");
    }

    // =========================================================================
    //  Settings persistence
    // =========================================================================

    /** Writes the current registry & bindings into {@link Settings} via {@link Context}. */
    public void persistToSettings() {
        Settings s = Context.getSettings();
        if (s == null) {
            log.warning("Context has no settings – cannot persist multi-model registry");
            return;
        }
        registryLock.readLock().lock();
        try {
            s.setOllamaModelConfigs(new LinkedHashMap<>(modelConfigs));
            Map<String, String> flatBindings = new LinkedHashMap<>();
            for (Map.Entry<ModelScenario, String> e : scenarioBindings.entrySet()) {
                flatBindings.put(e.getKey().name(), e.getValue());
            }
            s.setOllamaScenarioBindings(flatBindings);
        } finally {
            registryLock.readLock().unlock();
        }
        Context.saveSettings();
    }

    /** Loads registry & bindings from {@link Settings}, merging with any existing defaults. */
    public void loadFromSettings() {
        Settings s = Context.getSettings();
        if (s == null) return;
        Map<String, OllamaModelConfig> storedCfgs = s.getOllamaModelConfigs();
        Map<String, String> storedBindings = s.getOllamaScenarioBindings();
        if (storedCfgs != null && !storedCfgs.isEmpty()) {
            registryLock.writeLock().lock();
            try {
                modelConfigs.clear();
                modelConfigs.putAll(storedCfgs);
                if (!modelConfigs.containsKey("default")) {
                    modelConfigs.put("default", new OllamaModelConfig(
                            "default", "Default (llama3.2)", "llama3.2"));
                }
                scenarioBindings.clear();
                if (storedBindings != null) {
                    for (Map.Entry<String, String> e : storedBindings.entrySet()) {
                        try {
                            ModelScenario sc = ModelScenario.valueOf(e.getKey());
                            if (modelConfigs.containsKey(e.getValue())) {
                                scenarioBindings.put(sc, e.getValue());
                            }
                        } catch (IllegalArgumentException ignored) {
                        }
                    }
                }
                for (ModelScenario sc : ModelScenario.values()) {
                    scenarioBindings.putIfAbsent(sc, "default");
                }
            } finally {
                registryLock.writeLock().unlock();
            }
            log.log(Level.INFO, "Loaded multi-model registry from settings: {0} config(s)",
                    modelConfigs.size());
        }
    }
}
