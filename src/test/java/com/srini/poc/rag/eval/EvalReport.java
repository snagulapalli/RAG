package com.srini.poc.rag.eval;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Writes machine-readable reports and a human-readable summary table to build/eval/. */
public final class EvalReport {

    public static final Path DIR = Path.of("build", "eval");
    public static final Path SUMMARY = DIR.resolve("summary.md");

    private EvalReport() {
    }

    /** One scored metric against its floor. {@code higherIsBetter=false} flips the comparison. */
    public record Row(String metric, double current, double floor, boolean higherIsBetter) {
        public boolean passes() {
            return higherIsBetter ? current + 1e-9 >= floor : current <= floor + 1e-9;
        }
    }

    public static Path write(String name, Map<String, Object> report) {
        try {
            Files.createDirectories(DIR);
            Path out = DIR.resolve(name + ".json");
            new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT).writeValue(out.toFile(), report);
            return out;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Appends a titled markdown table to the combined summary (the Gradle eval task resets it first). */
    public static synchronized void appendSummary(String title, List<Row> rows) {
        StringBuilder sb = new StringBuilder("\n### ").append(title).append("\n\n")
                .append("| metric | current | floor | status |\n|---|---|---|---|\n");
        for (Row r : rows) {
            sb.append(String.format(Locale.ROOT, "| %s | %.2f | %s%.2f | %s |%n",
                    r.metric(), r.current(), r.higherIsBetter() ? ">= " : "<= ", r.floor(),
                    r.passes() ? "PASS" : "**FAIL**"));
        }
        try {
            Files.createDirectories(DIR);
            Files.writeString(SUMMARY, sb.toString(), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Fails with one message listing every regressed metric. */
    public static void assertAllPass(List<Row> rows) {
        List<String> failed = rows.stream().filter(r -> !r.passes())
                .map(r -> String.format(Locale.ROOT, "%s=%.2f (floor %s%.2f)", r.metric(), r.current(),
                        r.higherIsBetter() ? ">= " : "<= ", r.floor()))
                .toList();
        if (!failed.isEmpty()) {
            throw new AssertionError("Eval regression: " + String.join(", ", failed));
        }
    }
}
