package com.srini.poc.rag.eval;

import java.util.List;

/**
 * One labeled eval question.
 *
 * @param mustContain AND of OR-groups: every inner list must have at least one alternative
 *                    present (case-insensitive) in the answer. Empty for unanswerable cases.
 */
public record GoldenCase(
        String id,
        String category,
        String question,
        boolean answerable,
        List<String> expectedSources,
        List<List<String>> mustContain
) {
}
