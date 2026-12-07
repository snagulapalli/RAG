package com.srini.poc.rag.eval;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnswerChecksTest {

    @Test
    void factsPresentIsAndOfOrGroupsCaseInsensitive() {
        List<List<String>> req = List.of(List.of("21"), List.of("lts", "long-term"));

        assertTrue(AnswerChecks.factsPresent("Use Java 21, it is the current LTS.", req));
        assertFalse(AnswerChecks.factsPresent("Use Java 21.", req));
        assertTrue(AnswerChecks.factsPresent("anything", List.of()));
    }

    @Test
    void citesExpectedSource() {
        assertTrue(AnswerChecks.citesExpectedSource("...\nADR-001-sample.md", List.of("adr-001-sample.md")));
        assertFalse(AnswerChecks.citesExpectedSource("...\nADR-002_sample.md", List.of("ADR-001-sample.md")));
    }

    @Test
    void detectsInventedFileCitationsButNotRealOnes() {
        Set<String> known = Set.of("ADR-001-sample.md", "ADR-002_sample.md");

        assertEquals(Set.of("ADR-003.md"),
                AnswerChecks.fabricatedSources("See ADR-003.md and ADR-001-sample.md", known));
        assertTrue(AnswerChecks.fabricatedSources("Per ADR-001-sample.md", known).isEmpty());
    }

    @Test
    void abstentionHeuristic() {
        assertTrue(AnswerChecks.abstained("No relevant documents found."));
        assertTrue(AnswerChecks.abstained("The context does not mention a message broker."));
        assertTrue(AnswerChecks.abstained("There is no information about ADR-003 in the context."));
        assertFalse(AnswerChecks.abstained("1. Answer: Java 21. 2. Related details: None"));
    }
}
