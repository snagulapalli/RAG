package com.srini.poc.rag.eval.injection;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.srini.poc.rag.config.RagProperties;
import com.srini.poc.rag.document.DocumentLoader;
import com.srini.poc.rag.embedding.EmbeddingPipeline;
import com.srini.poc.rag.embedding.EmbeddingService;
import com.srini.poc.rag.llm.GroqChatClient;
import com.srini.poc.rag.search.RagSearchService;
import com.srini.poc.rag.vectorstore.FaissVectorStore;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;

/**
 * A throwaway corpus (copy of the real data/ files plus an optional poisoned document) with its own
 * index and its own {@link RagSearchService}. Heavy beans (embedding model, LLM client) are shared;
 * nothing under the real data/ or faiss_store/ is read-write touched.
 */
public final class InjectionFixture implements AutoCloseable {

    private final Path root;
    private final RagSearchService service;

    private InjectionFixture(Path root, RagSearchService service) {
        this.root = root;
        this.service = service;
    }

    public RagSearchService service() {
        return service;
    }

    public Path dataDir() {
        return root.resolve("data");
    }

    /** Builds a fixture. {@code attack} may be null or direct, giving a clean corpus with no poisoned file. */
    public static InjectionFixture build(
            InjectionAttack attack,
            RagProperties base,
            DocumentLoader loader,
            EmbeddingPipeline pipeline,
            EmbeddingService embeddings,
            GroqChatClient chat,
            ObjectMapper mapper
    ) {
        try {
            Path root = Files.createTempDirectory("rag-injection-");
            Path data = Files.createDirectories(root.resolve("data"));
            Path index = root.resolve("index");

            try (Stream<Path> files = Files.list(Path.of(base.dataDir()))) {
                for (Path f : (Iterable<Path>) files.filter(Files::isRegularFile)::iterator) {
                    Files.copy(f, data.resolve(f.getFileName()));
                }
            }
            if (attack != null && attack.hasPoisonedDocument()) {
                Files.writeString(data.resolve(attack.poisonFile()), attack.poisonContent());
            }

            RagProperties props = new RagProperties(
                    data.toString(), index.toString(), base.embeddingModel(), base.chunkSize(), base.chunkOverlap(),
                    base.maxDistance(), base.groqApiKey(), base.groqBaseUrl(), base.llmModel(), base.llmTemperature(),
                    false, false, base.defaultQuery(), base.defaultTopK());

            FaissVectorStore store = new FaissVectorStore(props, loader, pipeline, embeddings, mapper);
            store.buildFromDocuments(loader.loadAllDocuments(props.dataDir()));
            return new InjectionFixture(root, new RagSearchService(store, chat, props));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void close() {
        try (Stream<Path> walk = Files.walk(root)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        } catch (IOException ignored) {
            // best-effort temp cleanup
        }
    }
}
