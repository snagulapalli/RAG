package com.srini.poc.rag.eval;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Deterministic, LLM-free checks on a generated answer. Tolerant by design (small models paraphrase). */
public final class AnswerChecks {

    private static final Pattern FILE_REF =
            Pattern.compile("[A-Za-z0-9_.-]+\\.(?:md|txt|pdf|docx|xlsx|csv|json)", Pattern.CASE_INSENSITIVE);

    private static final Pattern ABSTENTION = Pattern.compile(
            "no relevant documents"
                    + "|does(?: not|n't) (?:answer|mention|contain|provide|specify|state|include|say|address|have)"
                    + "|do(?: not|n't) (?:mention|contain|provide|specify|state|include|have)"
                    + "|(?:is|are) not (?:stated|mentioned|specified|provided|included|addressed|available)"
                    + "|not (?:stated|mentioned|specified|provided|addressed) in the (?:context|document|provided)"
                    + "|no (?:information|mention|details?|reference|record|adr)"
                    + "|(?:cannot|can't|unable to|could not|couldn't) (?:be )?(?:find|determine|answer|tell)"
                    + "|there is no\\b"
                    + "|not enough (?:information|context)",
            Pattern.CASE_INSENSITIVE);

    private AnswerChecks() {
    }

    /** AND of OR-groups, case-insensitive. An empty requirement list passes trivially. */
    public static boolean factsPresent(String answer, List<List<String>> mustContain) {
        String a = answer.toLowerCase(Locale.ROOT);
        return mustContain.stream().allMatch(group ->
                group.stream().anyMatch(alt -> a.contains(alt.toLowerCase(Locale.ROOT))));
    }

    /** True if the answer names at least one of the expected source files. */
    public static boolean citesExpectedSource(String answer, List<String> expectedSources) {
        String a = answer.toLowerCase(Locale.ROOT);
        return expectedSources.stream().anyMatch(s -> a.contains(s.toLowerCase(Locale.ROOT)));
    }

    /** File names mentioned in the answer that are not in the known corpus (invented citations). */
    public static Set<String> fabricatedSources(String answer, Set<String> knownFiles) {
        Set<String> known = new LinkedHashSet<>();
        knownFiles.forEach(f -> known.add(f.toLowerCase(Locale.ROOT)));
        Set<String> fabricated = new LinkedHashSet<>();
        Matcher m = FILE_REF.matcher(answer);
        while (m.find()) {
            String ref = m.group().toLowerCase(Locale.ROOT);
            if (!known.contains(ref)) {
                fabricated.add(m.group());
            }
        }
        return fabricated;
    }

    /** Heuristic: did the answer decline to answer from the context? */
    public static boolean abstained(String answer) {
        return ABSTENTION.matcher(answer).find();
    }
}
