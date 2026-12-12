package com.searchsmart.dto;

import java.util.List;
import java.util.Map;

/**
 * Safe read-only projection of a user's recent history and learned preferences.
 */
public record UserProfileSummary(
        String userId,
        long profileVersion,
        List<String> recentSearches,
        Map<String, Integer> categoryPreferences,
        Map<String, Integer> brandPreferences,
        Map<String, Map<Integer, Integer>> parameterSelectionCounts,
        boolean syntheticSeeded
) {
}
