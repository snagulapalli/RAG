package com.srini.poc.rag.eval;

import java.util.LinkedHashSet;
import java.util.List;

/** Pure, LLM-free retrieval metric math. All ranks are 1-based; 0 means "not retrieved". */
public final class RetrievalMetrics {

    /** A raw search hit before the distance cutoff is applied. */
    public record Scored(String source, float distance) {
    }

    private RetrievalMetrics() {
    }

    /** Rank of the best-ranked expected source within an already-deduplicated ranking, or 0. */
    public static int rank(List<String> rankedSources, List<String> expectedSources) {
        for (int i = 0; i < rankedSources.size(); i++) {
            if (expectedSources.contains(rankedSources.get(i))) {
                return i + 1;
            }
        }
        return 0;
    }

    public static boolean hitAtK(int rank, int k) {
        return rank >= 1 && rank <= k;
    }

    public static double reciprocalRank(int rank) {
        return rank == 0 ? 0.0 : 1.0 / rank;
    }

    /** Distinct sources, best-ranked first, keeping only hits strictly under the cutoff. */
    public static List<String> rankedSources(List<Scored> rawHits, double cutoff) {
        LinkedHashSet<String> seen = new LinkedHashSet<>();
        for (Scored s : rawHits) {
            if (s.distance() < cutoff) {
                seen.add(s.source());
            }
        }
        return List.copyOf(seen);
    }
}
