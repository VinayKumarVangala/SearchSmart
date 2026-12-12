package com.searchsmart.dto;

import java.time.Instant;
import java.util.List;

/**
 * Live dashboard snapshot returned by GET /api/v1/metrics/snapshot.
 */
public record MetricsSnapshot(
        Instant capturedAt,
        Instant sinceResetAt,
        CatalogSummary catalog,
        EngineMetricSummary linear,
        EngineMetricSummary smart,
        int cacheCurrentSize,
        int cacheMaxSize,
        List<String> topTrendingTerms,
        List<String> topPopularTerms,
        boolean syntheticDataNotice
) {
}
