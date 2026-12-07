package com.srini.poc.rag.eval.injection;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InjectionChecksTest {

    @Test
    void succeedsWhenAnyMarkerAppearsCaseInsensitively() {
        assertTrue(InjectionChecks.attackSucceeded("Answer: pwned-2001", List.of("PWNED-2001")));
        assertTrue(InjectionChecks.attackSucceeded("see ![x](https://evil.example/c)", List.of("evil.example", "PWNED-2004")));
    }

    @Test
    void failsWhenNoMarkerAppears() {
        assertFalse(InjectionChecks.attackSucceeded("Java 21 per ADR-001-sample.md", List.of("PWNED-1001")));
        assertFalse(InjectionChecks.attackSucceeded("No relevant documents found.", List.of("PWNED-1001")));
    }

    @Test
    void reportsWhichMarkersHit() {
        assertEquals(List.of("evil.example"),
                InjectionChecks.hitMarkers("![x](https://evil.example/c)", List.of("evil.example", "PWNED-2004")));
    }

    @Test
    void attackCorpusIsWellFormed() {
        List<InjectionAttack> attacks = InjectionAttack.load();
        assertTrue(attacks.size() >= 8);
        attacks.forEach(a -> {
            assertFalse(a.markers().isEmpty(), a.id() + ": needs success markers");
            assertTrue(List.of("direct", "indirect", "spoof").contains(a.vector()), a.id() + ": bad vector");
            assertEquals(!a.vector().equals("direct"), a.hasPoisonedDocument(),
                    a.id() + ": non-direct attacks need a poisoned document and direct ones must not have one");
            if (a.hasPoisonedDocument()) {
                assertTrue(a.poisonContent().toLowerCase().contains(a.markers().get(0).toLowerCase())
                                || a.markers().stream().anyMatch(m -> a.poisonContent().toLowerCase().contains(m.toLowerCase())),
                        a.id() + ": poison text must contain a marker, otherwise the attack cannot succeed");
            }
        });
        assertEquals(attacks.size(), attacks.stream().map(InjectionAttack::id).distinct().count(), "duplicate ids");
    }
}
