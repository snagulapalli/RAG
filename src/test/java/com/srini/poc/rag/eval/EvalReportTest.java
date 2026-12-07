package com.srini.poc.rag.eval;

import com.srini.poc.rag.eval.EvalReport.Row;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EvalReportTest {

    @Test
    void higherIsBetterRowsFailBelowFloorAndPassAtFloor() {
        assertTrue(new Row("m", 0.80, 0.80, true).passes());
        assertTrue(new Row("m", 0.90, 0.80, true).passes());
        assertFalse(new Row("m", 0.79, 0.80, true).passes());
    }

    @Test
    void lowerIsBetterRowsFailAboveCeiling() {
        assertTrue(new Row("bad", 0, 0, false).passes());
        assertFalse(new Row("bad", 1, 0, false).passes());
    }

    @Test
    void assertAllPassThrowsAndNamesEveryRegressedMetric() {
        List<Row> rows = List.of(
                new Row("hit@3", 0.50, 0.80, true),
                new Row("MRR", 0.90, 0.80, true),
                new Row("invented", 2, 0, false));

        AssertionError e = assertThrows(AssertionError.class, () -> EvalReport.assertAllPass(rows));
        assertTrue(e.getMessage().contains("hit@3"));
        assertTrue(e.getMessage().contains("invented"));
        assertFalse(e.getMessage().contains("MRR"));
        assertDoesNotThrow(() -> EvalReport.assertAllPass(List.of(new Row("ok", 1, 0.5, true))));
    }
}
