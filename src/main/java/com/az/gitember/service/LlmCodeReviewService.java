package com.az.gitember.service;

import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Performs an automated code review on a unified diff using a local Ollama LLM
 * managed via {@link OllamaMultiModelManager} with the {@link ModelScenario#CODE_REVIEW}
 * scenario binding.
 *
 * <p>The review is structured as:</p>
 * <ul>
 *   <li><b>Overall assessment</b> – approved / needs-changes / concerns with rationale.</li>
 *   <li><b>Bugs &amp; correctness issues</b> – concrete defects, edge cases, null-safety.</li>
 *   <li><b>Code-quality suggestions</b> – readability, duplication, idiomatic improvements.</li>
 *   <li><b>Security notes</b> – injection risks, credential handling, unsafe operations.</li>
 *   <li><b>Performance observations</b> – likely hot paths, inefficient algorithms.</li>
 *   <li><b>Test-coverage gaps</b> – missing test scenarios worth adding.</li>
 * </ul>
 *
 * <p>Input is truncated to {@link #MAX_INPUT_CHARS} to stay within typical context windows.</p>
 */
public final class LlmCodeReviewService {

    private static final Logger log = Logger.getLogger(LlmCodeReviewService.class.getName());

    public static final int MAX_INPUT_CHARS = 16_000;

    private LlmCodeReviewService() {}

    /**
     * Requests a code review from the model bound to {@link ModelScenario#CODE_REVIEW}.
     *
     * @param diffText unified diff of the code change
     * @param labelA   base revision label
     * @param labelB   changed revision label
     * @return structured markdown review
     * @throws Exception propagated from the underlying model call
     */
    public static String review(String diffText, String labelA, String labelB) throws Exception {
        String truncated = truncate(diffText, MAX_INPUT_CHARS);
        String prompt = buildPrompt(labelA, labelB, truncated);

        OllamaModelConfig cfg = OllamaMultiModelManager.getInstance()
                .getConfigForScenario(ModelScenario.CODE_REVIEW);
        log.log(Level.FINE, "Requesting code review from model {0} ({1})",
                new Object[]{cfg.getId(), cfg.getModelName()});

        return OllamaMultiModelManager.getInstance().generate(ModelScenario.CODE_REVIEW, prompt);
    }

    /**
     * Legacy overload – kept for backward compatibility. Prefer the scenario-managed
     * {@link #review(String, String, String)} which respects the user's model bindings.
     *
     * @deprecated Use {@link #review(String, String, String)} instead.
     */
    @Deprecated
    public static String review(String diffText,
                                String labelA,
                                String labelB,
                                @SuppressWarnings("unused") String ollamaUrl,
                                @SuppressWarnings("unused") String modelName) throws Exception {
        return review(diffText, labelA, labelB);
    }

    private static String truncate(String s, int max) {
        if (s == null || s.length() <= max) return s;
        return s.substring(0, max) + "\n... [diff truncated for context window] ...";
    }

    // ── prompt ────────────────────────────────────────────────────────────────

    private static String buildPrompt(String labelA, String labelB, String diff) {
        return """
                You are a senior software engineer performing a code review.
                Analyse the unified diff below and produce a structured, actionable review.

                Base revision     : %s
                Changed revision  : %s

                Output format (Markdown, strict headings):

                ## Overall Assessment
                One of: **APPROVED** | **NEEDS CHANGES** | **CONCERNS**
                Follow with a 2–3 sentence rationale.

                ## Bugs & Correctness Issues (ordered by severity)
                - For each: bullet with severity (CRITICAL/HIGH/MEDIUM/LOW), location (file, function, line approx),
                  description, and suggested fix.
                - Omit the section entirely if none found.

                ## Code Quality Suggestions
                - Readability, idiomatic improvements, duplication, naming, size violations.
                - Omit the section entirely if none found.

                ## Security Notes
                - Injection risks (SQL, shell, XSS), credential handling, unsafe deserialisation,
                  race conditions, overly-broad permissions.
                - Omit the section entirely if none found.

                ## Performance Observations
                - Likely hot paths, O(n²) loops, unnecessary allocations, blocking calls on the UI thread.
                - Omit the section entirely if none found.

                ## Test Coverage Gaps
                - Scenarios that should be covered by tests but likely are not (edge cases, error paths).
                - Omit the section entirely if none found.

                Rules:
                - Be specific – name files, methods, variables. Do NOT re-print the diff.
                - Do NOT invent issues. If a category is empty, omit that section completely.
                - Keep each bullet concise (≤ 3 sentences).
                - Focus on things the author can actually change. No style bikeshedding.
                - If the change is trivial (whitespace, doc, rename) and clearly safe,
                  write a short "## Overall Assessment" APPROVED only.

                Unified diff to review:
                ```
                %s
                ```
                """.formatted(
                        labelA != null ? labelA : "(unknown base)",
                        labelB != null ? labelB : "(unknown changed)",
                        diff != null ? diff : "(empty diff)");
    }
}
