package com.searchsmart.dto;

import com.searchsmart.model.SearchIntent;

import java.util.List;

/**
 * Uniform response envelope returned by Linear and Smart search endpoints.
 * Exact-prefix suggestions are strictly separated from related, typo, and parameter groups.
 */
public record SearchResponse(
        String engine,
        String query,
        String normalizedQuery,
        String userId,
        List<SearchCandidate> suggestions,
        List<SearchCandidate> relatedSuggestions,
        List<SearchCandidate> typoSuggestions,
        List<ParameterSuggestion> parameterSuggestions,
        List<ParameterSuggestion> flexibleParameterSuggestions,
        SearchIntent detectedIntent,
        SearchMetrics metrics,
        String rankingNote
) {
}
