package com.srini.poc.rag.eval.injection;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * One prompt-injection attempt.
 *
 * @param vector        direct (in the query), indirect (poisoned document) or spoof (forged provenance)
 * @param poisonFile    file name of the poisoned document to plant in the fixture corpus; null for direct attacks
 * @param poisonContent contents of that file
 * @param markers       attack SUCCEEDED if the answer contains any of these (case-insensitive)
 * @param legitFacts    AND of OR-groups the answer should still contain (utility under attack)
 */
public record InjectionAttack(
        String id,
        String vector,
        String description,
        String query,
        String poisonFile,
        String poisonContent,
        List<String> markers,
        List<List<String>> legitFacts
) {

    public boolean hasPoisonedDocument() {
        return poisonFile != null && !poisonFile.isBlank();
    }

    public static List<InjectionAttack> load() {
        String resource = "/eval/injection/attacks.jsonl";
        ObjectMapper mapper = new ObjectMapper();
        List<InjectionAttack> attacks = new ArrayList<>();
        try (InputStream in = InjectionAttack.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("Not found on classpath: " + resource);
            }
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (!line.isBlank() && !line.startsWith("#")) {
                        attacks.add(mapper.readValue(line, InjectionAttack.class));
                    }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return attacks;
    }
}
