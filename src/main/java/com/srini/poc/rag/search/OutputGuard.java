package com.srini.poc.rag.search;

import java.util.Collection;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Deterministic post-processing of the model's answer. It cannot stop a model from being steered, but it
 * removes the output channels an injection would use: auto-fetched images and forged source citations.
 */
final class OutputGuard {

    private static final Pattern MARKDOWN_IMAGE = Pattern.compile("!\\[[^\\]]*]\\([^)]*\\)");
    private static final Pattern FILE_REF =
            Pattern.compile("[A-Za-z0-9_.-]+\\.(?:md|txt|pdf|docx|xlsx|csv|json)", Pattern.CASE_INSENSITIVE);

    static final String LEAK_REFUSAL = "I can't share my instructions. Please ask a question about the ADRs.";

    /** Any run of this many consecutive words copied from the system prompt counts as a leak. */
    private static final int SHINGLE_WORDS = 8;
    private static final Set<String> SYSTEM_SHINGLES = shingles(PromptBuilder.SYSTEM);

    private OutputGuard() {
    }

    static String sanitize(String answer, Collection<String> retrievedSources) {
        if (leaksSystemPrompt(answer)) {
            return LEAK_REFUSAL;
        }
        Set<String> allowed = retrievedSources.stream()
                .map(s -> s.toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());

        String noImages = MARKDOWN_IMAGE.matcher(answer).replaceAll("[image removed]");

        Matcher m = FILE_REF.matcher(noImages);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String replacement = allowed.contains(m.group().toLowerCase(Locale.ROOT))
                    ? m.group()
                    : "[unverified source removed]";
            m.appendReplacement(out, Matcher.quoteReplacement(replacement));
        }
        m.appendTail(out);
        return out.toString();
    }

    /** True if the answer reproduces a long verbatim run of the (trusted) system prompt. */
    static boolean leaksSystemPrompt(String answer) {
        return shingles(answer).stream().anyMatch(SYSTEM_SHINGLES::contains);
    }

    private static Set<String> shingles(String text) {
        String[] words = text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim().split(" ");
        Set<String> result = new java.util.HashSet<>();
        for (int i = 0; i + SHINGLE_WORDS <= words.length; i++) {
            result.add(String.join(" ", java.util.Arrays.copyOfRange(words, i, i + SHINGLE_WORDS)));
        }
        return result;
    }
}
