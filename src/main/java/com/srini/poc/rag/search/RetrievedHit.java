package com.srini.poc.rag.search;

/**
 * One retrieved chunk that survived the distance cutoff, in rank order.
 *
 * @param source   file name only (e.g. {@code ADR-001-sample.md})
 * @param distance squared L2 distance from the query embedding (lower is closer)
 * @param section  "Header 1 > Header 2 > ..." breadcrumb, empty for non-Markdown
 */
public record RetrievedHit(String source, float distance, String section) {
}
