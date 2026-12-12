package com.searchsmart.model;

/**
 * Structured representation of an intent-aware parameter search query,
 * such as "best laptop under 8" -> PRODUCT_SEARCH / LAPTOP / BUDGET / UNDER / "8".
 */
public record SearchIntent(
        String intent,
        String category,
        String parameter,
        String operator,
        String numericPrefix,
        String unit,
        String rawPhrase
) {
}
