package com.searchsmart.dto;

/**
 * Per-request measured execution metrics returned alongside suggestions.
 * Clearly separates pure algorithmic retrieval latency from total end-to-end latency.
 */
public record SearchMetrics(
        long latencyNanos,
        long retrievalNanos,
        long intelligenceNanos,
        int candidateCount,
        int returnedCount,
        int termsScanned,
        int trieNodesVisited,
        boolean cacheHit,
        boolean incrementalHit,
        int incrementalCharsReused,
        boolean typoFallbackUsed
) {
}
