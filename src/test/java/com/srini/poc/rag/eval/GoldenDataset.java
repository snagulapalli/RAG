package com.srini.poc.rag.eval;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Loads the golden eval set from the test classpath (one JSON object per line). */
public final class GoldenDataset {

    public static final String DEFAULT_RESOURCE = "/eval/golden.jsonl";

    private GoldenDataset() {
    }

    public static List<GoldenCase> load() {
        return load(DEFAULT_RESOURCE);
    }

    public static List<GoldenCase> load(String resource) {
        ObjectMapper mapper = new ObjectMapper();
        List<GoldenCase> cases = new ArrayList<>();
        try (InputStream in = GoldenDataset.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("Golden dataset not found on classpath: " + resource);
            }
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (!line.isBlank() && !line.startsWith("#")) {
                        cases.add(mapper.readValue(line, GoldenCase.class));
                    }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read " + resource, e);
        }
        return cases;
    }
}
