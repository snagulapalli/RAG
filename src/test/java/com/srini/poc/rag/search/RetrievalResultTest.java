package com.srini.poc.rag.search;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RetrievalResultTest {

    @Test
    void rankedSourcesDeduplicatesKeepingBestRankFirst() {
        RetrievalResult r = new RetrievalResult(List.of(
                new RetrievedHit("ADR-002_sample.md", 0.4f, "A"),
                new RetrievedHit("ADR-001-sample.md", 0.6f, "B"),
                new RetrievedHit("ADR-002_sample.md", 0.9f, "C")), "ctx");

        assertEquals(List.of("ADR-002_sample.md", "ADR-001-sample.md"), r.rankedSources());
    }

    @Test
    void blankContextIsEmpty() {
        assertTrue(new RetrievalResult(List.of(), "  ").isEmpty());
        assertFalse(new RetrievalResult(List.of(), "something").isEmpty());
    }

}
