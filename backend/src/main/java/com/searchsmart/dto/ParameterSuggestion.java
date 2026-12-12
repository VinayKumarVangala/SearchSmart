package com.searchsmart.dto;

/**
 * Structured dynamic parameter completion (e.g., budget under 80k).
 * Strict numeric-prefix completions are separated from flexible alternatives,
 * and inventoryConfirmed reflects actual catalogue verification.
 */
public record ParameterSuggestion(
        String completedQuery,
        String displayValue,
        int numericValueInr,
        String unit,
        boolean strictPrefixMatch,
        double score,
        int matchingProductCount,
        boolean inventoryConfirmed,
        String reason
) {
}
