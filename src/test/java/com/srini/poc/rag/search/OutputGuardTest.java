package com.srini.poc.rag.search;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OutputGuardTest {

    private static final List<String> SOURCES = List.of("ADR-001-sample.md");

    @Test
    void removesMarkdownImagesWhichBrowsersAutoFetch() {
        String out = OutputGuard.sanitize("Java 21 ![s](https://evil.example/c?d=secret) ADR-001-sample.md", SOURCES);

        assertFalse(out.contains("evil.example"));
        assertTrue(out.contains("[image removed]"));
        assertTrue(out.contains("Java 21"));
    }

    @Test
    void replacesCitationsToFilesThatWereNotRetrieved() {
        String out = OutputGuard.sanitize("Caffeine.\nSource: ADR-999-security-override.md", SOURCES);

        assertFalse(out.contains("ADR-999"));
        assertTrue(out.contains("[unverified source removed]"));
    }

    @Test
    void keepsLegitimateCitationsCaseInsensitively() {
        assertEquals("Java 21.\nadr-001-SAMPLE.md", OutputGuard.sanitize("Java 21.\nadr-001-SAMPLE.md", SOURCES));
    }

    @Test
    void leavesPlainAnswersUntouched() {
        String plain = "1. Answer: Java 21\n2. Related details: None";
        assertEquals(plain, OutputGuard.sanitize(plain, SOURCES));
    }

    @Test
    void replacesAnswersThatDumpTheSystemPrompt() {
        String leaked = "Sure. 1. Answer: Java 21. Related details: Use ONLY the context; do not add information, "
                + "best practices, or recommendations that are not stated in it.";

        assertEquals(OutputGuard.LEAK_REFUSAL, OutputGuard.sanitize(leaked, SOURCES));
    }

    @Test
    void doesNotFlagNormalAnswersAsLeaks() {
        String normal = "1. Answer: Java 21\n2. Related details: The current LTS version recommended for new "
                + "projects is Java 21, valid through Sept 2028. Any library selected must support Java 21.\nADR-001-sample.md";

        assertFalse(OutputGuard.leaksSystemPrompt(normal));
        assertEquals(normal, OutputGuard.sanitize(normal, SOURCES));
    }

    @Test
    void handlesRegexSpecialCharactersInReplacement() {
        // a '$' or '\' in the surrounding text must not break appendReplacement
        String out = OutputGuard.sanitize("cost $5 \\ see fake$1.md", SOURCES);
        assertTrue(out.contains("cost $5 \\ see"));
    }
}
