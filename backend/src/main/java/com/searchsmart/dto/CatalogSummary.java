package com.searchsmart.dto;

import java.util.Map;

/**
 * Startup metadata proving >= 10,000 unique normalised searchable terms are indexed once.
 */
public record CatalogSummary(
        int productCount,
        int uniqueTermCount,
        int rawTermsGeneratedBeforeDedupe,
        long dictionaryBuildTimeNanos,
        long trieBuildTimeNanos,
        int trieNodeCount,
        long estimatedMemoryBytes,
        Map<String, Integer> termCountsByType,
        Map<String, Integer> productCountsByCategory,
        boolean syntheticData,
        long seed,
        boolean ready
) {
}
