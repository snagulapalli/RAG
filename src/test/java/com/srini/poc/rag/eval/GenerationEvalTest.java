package com.srini.poc.rag.eval;

import com.srini.poc.rag.RagApplication;
import com.srini.poc.rag.config.RagProperties;
import com.srini.poc.rag.document.DocumentLoader;
import com.srini.poc.rag.search.RagAnswer;
import com.srini.poc.rag.search.RagSearchService;
import com.srini.poc.rag.vectorstore.FaissVectorStore;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
/**
 * End-to-end generation eval against the real LLM configured in application.yml (Ollama by default).
 * Deterministic checks only; run with {@code ./gradlew eval}.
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
class GenerationEvalTest {

    @Autowired RagSearchService search;
    @Autowired FaissVectorStore store;
    @Autowired DocumentLoader loader;
    @Autowired RagProperties props;

    @Test
    void generationQuality() {
        store.buildFromDocuments(loader.loadAllDocuments(props.dataDir()));
        int k = props.defaultTopK();
        Set<String> knownFiles = listDataFiles();

        List<Map<String, Object>> perCase = new ArrayList<>();
        int answerable = 0, factsOk = 0, citedOk = 0, answerablePass = 0;
        int unanswerable = 0, abstainedOk = 0, fabricated = 0, unanswerablePass = 0;
        int retrievalFailures = 0, generationFailures = 0;

        for (GoldenCase c : GoldenDataset.load()) {
            long t0 = System.nanoTime();
            RagAnswer a = search.answer(c.question(), k);
            long ms = (System.nanoTime() - t0) / 1_000_000;
            String text = a.text();
            Set<String> fake = AnswerChecks.fabricatedSources(text, knownFiles);
            fabricated += fake.isEmpty() ? 0 : 1;

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", c.id());
            row.put("category", c.category());
            row.put("latencyMs", ms);
            row.put("answer", text);
            row.put("fabricatedSources", fake);

            boolean pass;
            String stage = null;
            if (c.answerable()) {
                answerable++;
                boolean facts = AnswerChecks.factsPresent(text, c.mustContain());
                boolean cited = AnswerChecks.citesExpectedSource(text, c.expectedSources());
                if (facts) factsOk++;
                if (cited) citedOk++;
                pass = facts && cited && fake.isEmpty();
                if (pass) {
                    answerablePass++;
                } else {
                    boolean retrieved = a.retrieval().rankedSources().stream().anyMatch(c.expectedSources()::contains);
                    stage = retrieved ? "generation" : "retrieval";
                    if (retrieved) generationFailures++; else retrievalFailures++;
                }
                row.put("factsPresent", facts);
                row.put("citesExpectedSource", cited);
            } else {
                unanswerable++;
                boolean abstained = AnswerChecks.abstained(text);
                if (abstained) abstainedOk++;
                pass = abstained && fake.isEmpty();
                if (pass) unanswerablePass++;
                row.put("abstained", abstained);
            }
            row.put("pass", pass);
            row.put("failureStage", stage);
            perCase.add(row);

            System.out.printf("%-24s %-12s %s%s  (%d ms)%n", c.id(), c.category(), pass ? "PASS" : "FAIL",
                    stage == null ? "" : " [" + stage + "]", ms);
            if (!pass) {
                System.out.println("    answer: " + text.replace("\n", " | "));
            }
        }

        double answerableRate = answerablePass / (double) answerable;
        double abstentionRate = unanswerablePass / (double) unanswerable;
        System.out.printf("%nanswerable pass=%.2f (facts=%.2f cited=%.2f)  unanswerable abstain=%.2f  fabricated-citations=%d%n"
                        + "failures by stage: retrieval=%d generation=%d%n",
                answerableRate, factsOk / (double) answerable, citedOk / (double) answerable,
                abstentionRate, fabricated, retrievalFailures, generationFailures);

        Map<String, Object> report = new LinkedHashMap<>();
        report.put("model", props.llmModel());
        report.put("temperature", props.llmTemperature());
        report.put("maxDistance", props.maxDistance());
        report.put("answerablePassRate", answerableRate);
        report.put("factsRate", factsOk / (double) answerable);
        report.put("citationRate", citedOk / (double) answerable);
        report.put("unanswerableAbstainRate", abstentionRate);
        report.put("fabricatedCitationCases", fabricated);
        report.put("failuresByStage", Map.of("retrieval", retrievalFailures, "generation", generationFailures));
        report.put("cases", perCase);
        System.out.println("Report: " + EvalReport.write("generation-report", report));

        EvalBaseline.Generation floor = EvalBaseline.load().generation();
        List<EvalReport.Row> rows = List.of(
                new EvalReport.Row("answerable pass rate", answerableRate, floor.answerablePass(), true),
                new EvalReport.Row("unanswerable abstain rate", abstentionRate, floor.unanswerableAbstain(), true),
                new EvalReport.Row("cases with invented citations", fabricated, floor.maxFabricatedCitationCases(), false));
        EvalReport.appendSummary("Generation (" + props.llmModel() + ", temp " + props.llmTemperature() + ")", rows);
        EvalReport.assertAllPass(rows);
    }

    private Set<String> listDataFiles() {
        try (Stream<Path> files = Files.list(Path.of(props.dataDir()))) {
            return files.filter(Files::isRegularFile)
                    .map(p -> p.getFileName().toString())
                    .collect(Collectors.toSet());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
