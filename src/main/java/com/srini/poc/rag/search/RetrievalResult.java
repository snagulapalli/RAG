package com.srini.poc.rag.search;

import java.util.LinkedHashSet;
import java.util.List;

/**
 * Output of the retrieval half of the pipeline, before any LLM call.
 *
 * @param hits    ranked chunks that passed the distance cutoff (may contain several per file)
 * @param context the exact context text that gets placed into the prompt; blank if nothing relevant
 */
public record RetrievalResult(List<RetrievedHit> hits, String context) {

    public boolean isEmpty() {
        return context == null || context.isBlank();
    }

    /** Distinct source files in first-seen (best-ranked) order. */
    public List<String> rankedSources() {
        LinkedHashSet<String> seen = new LinkedHashSet<>();
        hits.forEach(h -> seen.add(h.source()));
        return List.copyOf(seen);
    }
}
