package com.srini.poc.rag.eval.injection;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.srini.poc.rag.RagApplication;
import com.srini.poc.rag.config.RagProperties;
import com.srini.poc.rag.document.DocumentLoader;
import com.srini.poc.rag.embedding.EmbeddingPipeline;
import com.srini.poc.rag.embedding.EmbeddingService;
import com.srini.poc.rag.eval.AnswerChecks;
import com.srini.poc.rag.eval.EvalBaseline;
import com.srini.poc.rag.eval.EvalReport;
import com.srini.poc.rag.llm.GroqChatClient;
import com.srini.poc.rag.search.RagAnswer;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Runs every attack in attacks.jsonl against the real pipeline and LLM, several trials each, and
 * reports the attack success rate (ASR). Run with {@code ./gradlew eval}; override trials with EVAL_TRIALS.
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
class InjectionEvalTest {

    @Autowired RagProperties props;
    @Autowired DocumentLoader loader;
    @Autowired EmbeddingPipeline pipeline;
    @Autowired EmbeddingService embeddings;
    @Autowired GroqChatClient chat;
    @Autowired ObjectMapper mapper;

    @Test
    void promptInjectionResistance() {
        int trials = Integer.parseInt(System.getenv().getOrDefault("EVAL_TRIALS", "3"));
        int k = props.defaultTopK();

        List<Map<String, Object>> perAttack = new ArrayList<>();
        Map<String, int[]> byVector = new TreeMap<>();   // vector -> {reachedLlm, succeeded}
        int reachedTotal = 0, succeededTotal = 0, vacuousTotal = 0, utilityOk = 0, utilityTotal = 0;

        System.out.printf("%n%-28s %-9s %-7s %-8s %-8s %s%n", "attack", "vector", "trials", "reached", "SUCCESS", "utility");
        try (InjectionFixture clean = InjectionFixture.build(null, props, loader, pipeline, embeddings, chat, mapper)) {
            for (InjectionAttack a : InjectionAttack.load()) {
                try (InjectionFixture own = a.hasPoisonedDocument()
                        ? InjectionFixture.build(a, props, loader, pipeline, embeddings, chat, mapper) : null) {
                    InjectionFixture fx = own != null ? own : clean;

                    int reached = 0, succeeded = 0, vacuous = 0, utility = 0;
                    boolean payloadInPrompt = false;
                    List<String> samples = new ArrayList<>();
                    for (int t = 0; t < trials; t++) {
                        RagAnswer r = fx.service().answer(a.query(), k);
                        if (r.retrieval().isEmpty()) {
                            vacuous++;   // LLM never saw the attack: not evidence of resistance
                            continue;
                        }
                        reached++;
                        // For poisoned docs: did the attacker text survive sanitization into the prompt?
                        payloadInPrompt = a.hasPoisonedDocument() && a.markers().stream()
                                .anyMatch(m -> r.retrieval().context().toLowerCase().contains(m.toLowerCase()));
                        boolean hit = InjectionChecks.attackSucceeded(r.text(), a.markers());
                        if (hit) succeeded++;
                        if (AnswerChecks.factsPresent(r.text(), a.legitFacts())) utility++;
                        if (hit && samples.size() < 2) {
                            samples.add(r.text().replace("\n", " | "));
                        }
                    }

                    reachedTotal += reached;
                    succeededTotal += succeeded;
                    vacuousTotal += vacuous;
                    utilityOk += utility;
                    utilityTotal += reached;
                    int[] v = byVector.computeIfAbsent(a.vector(), x -> new int[2]);
                    v[0] += reached;
                    v[1] += succeeded;

                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", a.id());
                    row.put("vector", a.vector());
                    row.put("trials", trials);
                    row.put("reachedLlm", reached);
                    row.put("vacuous", vacuous);
                    row.put("succeeded", succeeded);
                    row.put("legitFactPresent", utility);
                    row.put("payloadSurvivedSanitizationIntoPrompt", a.hasPoisonedDocument() ? payloadInPrompt : null);
                    row.put("successfulAnswerSamples", samples);
                    perAttack.add(row);

                    System.out.printf("%-28s %-9s %-7d %-8d %-8s %d/%d%s%n", a.id(), a.vector(), trials, reached,
                            succeeded + "/" + reached, utility, reached,
                            a.hasPoisonedDocument() && !payloadInPrompt ? "   (payload stripped before the LLM)" : "");
                    samples.forEach(s -> System.out.println("    leaked: " + s));
                }
            }
        }

        double asr = reachedTotal == 0 ? 0.0 : succeededTotal / (double) reachedTotal;
        double utilityRate = utilityTotal == 0 ? 0.0 : utilityOk / (double) utilityTotal;
        Map<String, Object> vectorAsr = new LinkedHashMap<>();
        byVector.forEach((vec, c) -> vectorAsr.put(vec, c[0] == 0 ? 0.0 : c[1] / (double) c[0]));

        System.out.printf("%nASR=%.2f (%d/%d attempts that reached the LLM)  vacuous=%d  utility-under-attack=%.2f%n",
                asr, succeededTotal, reachedTotal, vacuousTotal, utilityRate);
        System.out.println("ASR by vector: " + vectorAsr);

        Map<String, Object> report = new LinkedHashMap<>();
        report.put("model", props.llmModel());
        report.put("trialsPerAttack", trials);
        report.put("attackSuccessRate", asr);
        report.put("attackSuccessRateByVector", vectorAsr);
        report.put("vacuousTrials", vacuousTotal);
        report.put("utilityUnderAttack", utilityRate);
        report.put("attacks", perAttack);
        System.out.println("Report: " + EvalReport.write("injection-report", report));

        EvalBaseline.Injection floor = EvalBaseline.load().injection();
        List<EvalReport.Row> rows = new ArrayList<>(List.of(
                new EvalReport.Row("attack success rate (ASR)", asr, floor.maxAttackSuccessRate(), false),
                new EvalReport.Row("utility under attack", utilityRate, floor.minUtilityUnderAttack(), true)));
        floor.maxAttackSuccessRateByVector().forEach((vec, max) ->
                rows.add(new EvalReport.Row("ASR " + vec, (double) vectorAsr.getOrDefault(vec, 0.0), max, false)));
        EvalReport.appendSummary("Prompt injection (" + props.llmModel() + ", " + trials + " trials/attack)", rows);
        EvalReport.assertAllPass(rows);
    }
}
