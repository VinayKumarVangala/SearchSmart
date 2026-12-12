package com.searchsmart.model;

/**
 * Explicit source attribution for every suggestion returned to the UI.
 * Keeps exact-prefix matches visually and semantically separated from
 * related items, typo corrections, and structured parameter completions.
 */
public enum SuggestionSource {
    EXACT_PREFIX_LINEAR,
    EXACT_PREFIX_SMART,
    RELATED_PRODUCT,
    TYPO_CORRECTION,
    PARAMETER_STRICT,
    PARAMETER_FLEXIBLE
}
