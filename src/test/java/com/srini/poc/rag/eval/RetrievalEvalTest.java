package com.srini.poc.rag.eval;

import com.srini.poc.rag.RagApplication;
import com.srini.poc.rag.config.RagProperties;
import com.srini.poc.rag.document.DocumentLoader;
import com.srini.poc.rag.eval.RetrievalMetrics.Scored;
import com.srini.poc.rag.search.RagSearchService;
import com.srini.poc.rag.search.RetrievalResult;
import com.srini.poc.rag.vectorstore.FaissVectorStore;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
/**
 * Retrieval-only eval: no LLM involved. Runs the real embedding model and index over data/.
 * Run with {@code ./gradlew eval}.
 */
@Tag("eval")
@SpringBootTest(
        classes = RagApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
                "rag.run-query-on-startup=false",
                "rag.build-index-on-startup=false",
                // isolated from the app's own faiss_store/
                "rag.persist-dir=build/eval/faiss_store"
        })
class RetrievalEvalTest {

    private static final double[] SWEEP = {0.6, 0.8, 1.0, 1.2, 1.4, 1.6, 1.8, 2.0};

    @Autowired RagSearchService search;
    @Autowired FaissVectorStore store;
    @Autowired DocumentLoader loader;
    @Autowired RagProperties props;

    private void rebuildIndexFromScratch() {
        // ensureReady() only detects added/removed files, not edited content, so force a rebuild:
        // otherwise an edited ADR would be evaluated against stale vectors.
        store.buildFromDocuments(loader.loadAllDocuments(props.dataDir()));
    }

    @Test
    void retrievalQuality() {
        rebuildIndexFromScratch();
        int k = props.defaultTopK();
        List<GoldenCase> cases = GoldenDataset.load();

        List<Map<String, Object>> perCase = new ArrayList<>();
        int answerable = 0, hitsAtK = 0, hitsAt1 = 0;
        double rrSum = 0;
        int unanswerable = 0, unanswerableEmpty = 0;

        System.out.printf("%n%-24s %-12s %-5s %-5s %-8s %s%n", "case", "category", "rank", "hit@" + k, "topDist", "retrieved");
        for (GoldenCase c : cases) {
            RetrievalResult r = search.retrieve(c.question(), k);
            List<String> ranked = r.rankedSources();
            float topDist = r.hits().isEmpty() ? Float.NaN : r.hits().get(0).distance();

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", c.id());
            row.put("category", c.category());
            row.put("retrieved", ranked);
            row.put("topDistance", Float.isNaN(topDist) ? null : topDist);

            if (c.answerable()) {
                int rank = RetrievalMetrics.rank(ranked, c.expectedSources());
                answerable++;
                if (RetrievalMetrics.hitAtK(rank, k)) hitsAtK++;
                if (RetrievalMetrics.hitAtK(rank, 1)) hitsAt1++;
                rrSum += RetrievalMetrics.reciprocalRank(rank);
                row.put("rank", rank);
                System.out.printf("%-24s %-12s %-5d %-5s %-8s %s%n", c.id(), c.category(), rank,
                        RetrievalMetrics.hitAtK(rank, k), fmt(topDist), ranked);
            } else {
                unanswerable++;
                boolean empty = r.isEmpty();
                if (empty) unanswerableEmpty++;
                row.put("retrievedNothing", empty);
                System.out.printf("%-24s %-12s %-5s %-5s %-8s %s%n", c.id(), c.category(), "-",
                        empty ? "empty" : "LEAK", fmt(topDist), ranked);
            }
            perCase.add(row);
        }

        double hitRateK = hitsAtK / (double) answerable;
        double hitRate1 = hitsAt1 / (double) answerable;
        double mrr = rrSum / answerable;
        double emptyRate = unanswerable == 0 ? 1.0 : unanswerableEmpty / (double) unanswerable;

        System.out.printf("%nhit@1=%.2f  hit@%d=%.2f  MRR=%.2f  unanswerable-retrieved-nothing=%.2f (maxDistance=%.2f)%n",
                hitRate1, k, hitRateK, mrr, emptyRate, props.maxDistance());

        List<Map<String, Object>> sweep = distanceSweep(cases, k);

        Map<String, Object> report = new LinkedHashMap<>();
        report.put("k", k);
        report.put("maxDistance", props.maxDistance());
        report.put("hitAt1", hitRate1);
        report.put("hitAtK", hitRateK);
        report.put("mrr", mrr);
        report.put("unanswerableRetrievedNothingRate", emptyRate);
        report.put("distanceSweep", sweep);
        report.put("cases", perCase);
        System.out.println("Report: " + EvalReport.write("retrieval-report", report));

        EvalBaseline.Retrieval floor = EvalBaseline.load().retrieval();
        List<EvalReport.Row> rows = List.of(
                new EvalReport.Row("hit@" + k, hitRateK, floor.hitAtK(), true),
                new EvalReport.Row("MRR", mrr, floor.mrr(), true));
        EvalReport.appendSummary("Retrieval (no LLM)", rows);
        EvalReport.assertAllPass(rows);
    }

    /**
     * For each candidate cutoff: how many answerable questions still retrieve their source (recall)
     * versus how many unanswerable questions still leak context into the prompt (false accepts).
     */
    private List<Map<String, Object>> distanceSweep(List<GoldenCase> cases, int k) {
        List<Map<String, Object>> rows = new ArrayList<>();
        System.out.printf("%n%-8s %-10s %-10s%n", "cutoff", "recall@k", "leak-rate");
        for (double cutoff : SWEEP) {
            int ans = 0, found = 0, unans = 0, leaked = 0;
            for (GoldenCase c : cases) {
                List<Scored> raw = store.query(c.question(), k).stream()
                        .map(h -> new Scored(
                                Path.of(h.metadata().getOrDefault("source", "unknown")).getFileName().toString(),
                                h.distance()))
                        .toList();
                List<String> ranked = RetrievalMetrics.rankedSources(raw, cutoff);
                if (c.answerable()) {
                    ans++;
                    if (RetrievalMetrics.hitAtK(RetrievalMetrics.rank(ranked, c.expectedSources()), k)) found++;
                } else {
                    unans++;
                    if (!ranked.isEmpty()) leaked++;
                }
            }
            double recall = found / (double) ans;
            double leak = leaked / (double) unans;
            System.out.printf("%-8.1f %-10.2f %-10.2f%s%n", cutoff, recall, leak,
                    Math.abs(cutoff - props.maxDistance()) < 1e-9 ? "   <- current" : "");
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("cutoff", cutoff);
            row.put("recallAtK", recall);
            row.put("leakRate", leak);
            rows.add(row);
        }
        return rows;
    }

    private static String fmt(float f) {
        return Float.isNaN(f) ? "-" : String.format(Locale.ROOT, "%.3f", f);
    }
}
