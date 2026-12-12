package com.searchsmart.dto;

/**
 * Normalised internal request passed to both LinearSearchEngine and SmartSearchEngine.
 */
public record SearchRequest(
        String query,
        int limit,
        String userId,
        String sessionId,
        boolean incremental
) {
    public SearchRequest(String query, int limit, String userId) {
        this(query, limit, userId, null, true);
    }
}
