package com.searchsmart.service.intelligence;

/**
 * Typed weighted edge in the in-memory product relationship adjacency list.
 */
public record WeightedEdge(
        int targetProductId,
        double weight,
        String relationType
) {
}
