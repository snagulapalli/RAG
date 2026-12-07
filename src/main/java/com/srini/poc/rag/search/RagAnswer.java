package com.srini.poc.rag.search;

/** Final answer text together with the retrieval that produced it. */
public record RagAnswer(String text, RetrievalResult retrieval) {
}
