package com.srini.poc.rag.eval;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Guards the golden set itself: well-formed, unique ids, and consistent with data/. */
class GoldenDatasetTest {

    private final List<GoldenCase> cases = GoldenDataset.load();

    @Test
    void idsAreUniqueAndFieldsPresent() {
        Set<String> ids = new HashSet<>();
        for (GoldenCase c : cases) {
            assertFalse(c.id() == null || c.id().isBlank(), "id missing");
            assertTrue(ids.add(c.id()), "duplicate id: " + c.id());
            assertFalse(c.question() == null || c.question().isBlank(), c.id() + ": question missing");
        }
    }

    @Test
    void answerableCasesHaveSourcesAndFacts_unanswerableHaveNone() {
        for (GoldenCase c : cases) {
            if (c.answerable()) {
                assertFalse(c.expectedSources().isEmpty(), c.id() + ": answerable needs expectedSources");
                assertFalse(c.mustContain().isEmpty(), c.id() + ": answerable needs mustContain");
                c.mustContain().forEach(group ->
                        assertFalse(group.isEmpty(), c.id() + ": empty mustContain group"));
            } else {
                assertTrue(c.expectedSources().isEmpty(), c.id() + ": unanswerable must have no sources");
                assertTrue(c.mustContain().isEmpty(), c.id() + ": unanswerable must have no facts");
            }
        }
    }

    @Test
    void expectedSourcesExistInDataDir() {
        Path dataDir = Path.of("data");
        for (GoldenCase c : cases) {
            for (String source : c.expectedSources()) {
                assertTrue(Files.exists(dataDir.resolve(source)),
                        c.id() + ": expected source not found in data/: " + source);
            }
        }
    }

    @Test
    void datasetHasBothAnswerableAndUnanswerableCases() {
        long unanswerable = cases.stream().filter(c -> !c.answerable()).count();
        assertTrue(unanswerable >= 3, "need several unanswerable cases to detect hallucination");
        assertEquals(cases.size() - unanswerable, cases.stream().filter(GoldenCase::answerable).count());
        assertTrue(cases.size() - unanswerable >= 8, "need a meaningful set of answerable cases");
    }
}
