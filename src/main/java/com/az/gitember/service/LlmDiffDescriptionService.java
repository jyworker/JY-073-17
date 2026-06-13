package com.az.gitember.service;

import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Generates a human-readable AI description of a unified diff using a local
 * Ollama LLM, routed through {@link OllamaMultiModelManager} with the
 * {@link ModelScenario#DIFF_DESCRIPTION} scenario binding.
 *
 * <p>The description includes:</p>
 * <ul>
 *   <li>A plain-English summary of what changed and why it likely matters</li>
 *   <li>A bullet-list of key technical changes (APIs, logic, config)</li>
 *   <li>A note on potential impact (breaking changes, performance, security)</li>
 * </ul>
 *
 * <p>Input diff is truncated to {@link #MAX_DIFF_CHARS} before sending to
 * avoid exceeding typical model context windows.</p>
 *
 * <p>All calls are transparently performance-tracked by the manager so users
 * can compare latency and token usage across different model bindings.</p>
 */
public final class LlmDiffDescriptionService {

    private static final Logger log = Logger.getLogger(LlmDiffDescriptionService.class.getName());

    public static final int MAX_DIFF_CHARS = 12_000;

    private LlmDiffDescriptionService() {}

    /**
     * Asks the Ollama model currently bound to {@link ModelScenario#DIFF_DESCRIPTION}
     * to describe the changes captured in {@code diffText}.
     *
     * <p>This is the recommended entry point – it picks up the user's scenario
     * binding, supports hot-swapping, and records performance statistics.</p>
     *
     * @param diffText  unified diff text (will be truncated if necessary)
     * @param labelA    human-friendly name of the base revision (e.g. branch name)
     * @param labelB    human-friendly name of the changed revision
     * @return formatted description, never {@code null}
     * @throws Exception if the model call fails
     */
    public static String describe(String diffText,
                                  String labelA,
                                  String labelB) throws Exception {
        String truncated = diffText != null && diffText.length() > MAX_DIFF_CHARS
                ? diffText.substring(0, MAX_DIFF_CHARS) + "\n... [diff truncated] ..."
                : diffText;

        String prompt = buildPrompt(labelA, labelB, truncated);

        OllamaModelConfig cfg = OllamaMultiModelManager.getInstance()
                .getConfigForScenario(ModelScenario.DIFF_DESCRIPTION);
        log.log(Level.FINE, "Requesting diff description from model {0} ({1})",
                new Object[]{cfg.getId(), cfg.getModelName()});

        return OllamaMultiModelManager.getInstance()
                .generate(ModelScenario.DIFF_DESCRIPTION, prompt);
    }

    /**
     * Legacy overload – kept for API compatibility. The explicit {@code ollamaUrl}
     * and {@code modelName} parameters are ignored; the scenario binding from
     * {@link OllamaMultiModelManager} is used instead.
     *
     * @param diffText  unified diff text
     * @param labelA    base revision label
     * @param labelB    changed revision label
     * @param ollamaUrl <b>ignored</b> – use scenario bindings instead
     * @param modelName <b>ignored</b> – use scenario bindings instead
     * @return formatted description
     * @throws Exception if the model call fails
     * @deprecated Use {@link #describe(String, String, String)} which honours
     *             the configured scenario binding and performance tracks calls.
     */
    @Deprecated
    public static String describe(String diffText,
                                  String labelA,
                                  String labelB,
                                  @SuppressWarnings("unused") String ollamaUrl,
                                  @SuppressWarnings("unused") String modelName) throws Exception {
        return describe(diffText, labelA, labelB);
    }

    // ── prompt ────────────────────────────────────────────────────────────────

    private static String buildPrompt(String labelA, String labelB, String diff) {
        return """
                You are a senior software engineer reviewing a git diff.
                Analyse the unified diff shown below and write a concise, structured description.

                Base revision  : %s
                Changed revision: %s

                Requirements:
                1. **Summary** (2–4 sentences): What was changed at a high level?
                   What is the purpose of these changes?
                2. **Key technical changes** (bullet list, max 10 items):
                   Important logic, API, data-model, configuration or dependency changes.
                   Each bullet ≤ 2 sentences. Be specific — name files, methods, classes.
                3. **Potential impact** (bullet list, max 5 items):
                   Breaking changes, performance, security, test coverage, migration steps.
                   Omit this section if there is no notable impact.

                Rules:
                - Use plain, professional English — no filler phrases.
                - Do NOT repeat the raw diff lines — describe intent and effect instead.
                - If the diff is trivial (whitespace, comment-only), say so briefly.

                Diff:
                ```
                %s
                ```
                """.formatted(labelA, labelB, diff != null ? diff : "(empty diff)");
    }
}
