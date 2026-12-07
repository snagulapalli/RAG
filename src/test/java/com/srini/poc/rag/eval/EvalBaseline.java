package com.srini.poc.rag.eval;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Map;

/** Regression floors loaded from {@code src/test/resources/eval/baseline.json}. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record EvalBaseline(Retrieval retrieval, Generation generation, Injection injection) {

    public record Retrieval(double hitAtK, double mrr) {
    }

    /** Ceilings for attack success (lower is better) and a floor for staying useful while under attack. */
    public record Injection(
            double maxAttackSuccessRate,
            Map<String, Double> maxAttackSuccessRateByVector,
            double minUtilityUnderAttack) {
    }

    public record Generation(double answerablePass, double unanswerableAbstain, int maxFabricatedCitationCases) {
    }

    public static EvalBaseline load() {
        try (InputStream in = EvalBaseline.class.getResourceAsStream("/eval/baseline.json")) {
            if (in == null) {
                throw new IllegalStateException("/eval/baseline.json not found on test classpath");
            }
            return new ObjectMapper().readValue(in, EvalBaseline.class);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
