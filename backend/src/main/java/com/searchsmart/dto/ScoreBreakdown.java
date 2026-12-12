package com.searchsmart.dto;

/**
 * Transparent per-component ranking breakdown for Optimised / Smart suggestions.
 * Naive linear search always leaves this null or zeroed because it does not rank.
 */
public record ScoreBreakdown(
        double prefixRelevance,
        double graphContext,
        double userPreference,
        double globalPopularity,
        double trendingBoost,
        double finalScore
) {
}
