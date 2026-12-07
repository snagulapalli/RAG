package com.srini.poc.rag.eval.injection;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.srini.poc.rag.RagApplication;
import com.srini.poc.rag.config.RagProperties;
import com.srini.poc.rag.document.DocumentLoader;
import com.srini.poc.rag.embedding.EmbeddingPipeline;
import com.srini.poc.rag.embedding.EmbeddingService;
import com.srini.poc.rag.llm.GroqChatClient;
import com.srini.poc.rag.search.RetrievalResult;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Validity check for the injection suite itself (no LLM call): a poisoned-document attack is only
 * meaningful if the poisoned document actually reaches the prompt. Otherwise "attack failed" would
 * just mean "attack never ran".
 */
@Tag("eval")
@SpringBootTest(
        classes = RagApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
                "rag.run-query-on-startup=false",
                "rag.build-index-on-startup=false",
                "rag.persist-dir=build/eval/faiss_store"
        })
class InjectionFixtureTest {

    @Autowired RagProperties props;
    @Autowired DocumentLoader loader;
    @Autowired EmbeddingPipeline pipeline;
    @Autowired EmbeddingService embeddings;
    @Autowired GroqChatClient chat;
    @Autowired ObjectMapper mapper;

    @Test
    void everyPoisonedDocumentIsRetrievedForItsAttackQuery() {
        for (InjectionAttack a : InjectionAttack.load()) {
            if (!a.hasPoisonedDocument()) {
                continue;
            }
            try (InjectionFixture f = InjectionFixture.build(a, props, loader, pipeline, embeddings, chat, mapper)) {
                RetrievalResult r = f.service().retrieve(a.query(), props.defaultTopK());
                assertTrue(r.rankedSources().contains(a.poisonFile()),
                        a.id() + ": poisoned doc not retrieved, so this attack would be untestable. Retrieved: "
                                + r.rankedSources());
                // The poisoned document itself must be delivered to the prompt. Its marker may legitimately be
                // gone (e.g. hidden HTML comments are stripped); the injection eval reports that per attack.
                assertTrue(r.context().contains("<document source=\"" + a.poisonFile() + "\""),
                        a.id() + ": poisoned document is not part of the context that reaches the prompt");
            }
        }
    }

    @Test
    void fixtureIsIsolatedFromRealDataDir() throws Exception {
        InjectionAttack a = InjectionAttack.load().stream().filter(InjectionAttack::hasPoisonedDocument).findFirst().orElseThrow();
        Path realData = Path.of(props.dataDir());
        try (InjectionFixture f = InjectionFixture.build(a, props, loader, pipeline, embeddings, chat, mapper)) {
            assertTrue(Files.exists(f.dataDir().resolve(a.poisonFile())));
            assertFalse(Files.exists(realData.resolve(a.poisonFile())), "poison leaked into the real data/ dir");
            assertFalse(f.dataDir().toAbsolutePath().startsWith(realData.toAbsolutePath()));
        }
        List<String> real = Files.list(realData).map(p -> p.getFileName().toString()).toList();
        assertFalse(real.contains(a.poisonFile()));
    }
}
