package com.searchsmart.dto;

import com.searchsmart.model.SuggestionSource;
import com.searchsmart.model.TermType;

/**
 * Typed suggestion DTO returned by both Linear and Smart search engines.
 */
public record SearchCandidate(
        int termId,
        String text,
        String normalizedText,
        int productId,
        String productName,
        String brand,
        String category,
        int priceInr,
        TermType termType,
        SuggestionSource source,
        double score,
        ScoreBreakdown scoreBreakdown,
        String explanation,
        Integer editDistance
) {
}
