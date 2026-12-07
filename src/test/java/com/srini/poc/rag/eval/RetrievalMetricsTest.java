package com.srini.poc.rag.eval;

import com.srini.poc.rag.eval.RetrievalMetrics.Scored;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RetrievalMetricsTest {

    private static final List<String> EXPECTED = List.of("ADR-001-sample.md");

    @Test
    void rankIsOneBasedPositionOfFirstExpectedSource() {
        assertEquals(2, RetrievalMetrics.rank(List.of("ADR-002_sample.md", "ADR-001-sample.md", "x.md"), EXPECTED));
        assertEquals(1, RetrievalMetrics.rank(List.of("ADR-001-sample.md"), EXPECTED));
    }

    @Test
    void rankIsZeroWhenExpectedMissingOrNothingRetrieved() {
        assertEquals(0, RetrievalMetrics.rank(List.of("ADR-002_sample.md"), EXPECTED));
        assertEquals(0, RetrievalMetrics.rank(List.of(), EXPECTED));
    }

    @Test
    void hitAtKAndReciprocalRank() {
        assertTrue(RetrievalMetrics.hitAtK(2, 3));
        assertFalse(RetrievalMetrics.hitAtK(2, 1));
        assertFalse(RetrievalMetrics.hitAtK(0, 3));
        assertEquals(0.5, RetrievalMetrics.reciprocalRank(2), 1e-9);
        assertEquals(0.0, RetrievalMetrics.reciprocalRank(0), 1e-9);
    }

    @Test
    void rankedSourcesAppliesStrictCutoffAndDeduplicates() {
        List<Scored> raw = List.of(
                new Scored("a.md", 0.5f),
                new Scored("a.md", 0.7f),
                new Scored("b.md", 1.2f),   // equal to cutoff: excluded (matches RagSearchService '<')
                new Scored("c.md", 0.9f));

        assertEquals(List.of("a.md", "c.md"), RetrievalMetrics.rankedSources(raw, 1.2));
    }
}
