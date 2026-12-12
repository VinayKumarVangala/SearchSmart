package com.searchsmart.dto;

/**
 * Side-by-side comparison payload running both Linear and Smart engines on identical inputs.
 */
public record CompareSearchResponse(
        String query,
        int limit,
        String userId,
        SearchResponse linear,
        SearchResponse smart,
        ComparisonSummary comparisonSummary
) {
    public record ComparisonSummary(
            double retrievalSpeedupRatio,
            double endToEndSpeedupRatio,
            int linearTermsScanned,
            int smartTrieNodesVisited,
            int linearExactCount,
            int smartExactCount,
            boolean smartCacheHit,
            String explanation
    ) {
    }
}
