package com.searchsmart.dto;

/**
 * Per-engine aggregated performance summary exposed in the live metrics dashboard.
 */
public record EngineMetricSummary(
        String engine,
        long totalRequests,
        long lastLatencyNanos,
        double averageLatencyNanos,
        double medianLatencyNanos,
        double p95LatencyNanos,
        double averageRetrievalNanos,
        double throughputRequestsPerSecond,
        double averageTermsScanned,
        double averageTrieNodesVisited,
        double averageCandidateCount,
        long cacheHits,
        long cacheMisses,
        double cacheHitRate,
        double averageCacheHitLatencyNanos,
        double averageCacheMissLatencyNanos,
        long incrementalHits,
        long typoFallbacks
) {
}
