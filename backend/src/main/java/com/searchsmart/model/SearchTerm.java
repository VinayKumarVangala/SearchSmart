package com.searchsmart.model;

import java.util.Objects;

/**
 * Canonical searchable string entry stored in the shared dictionary and indexed in the Trie.
 * Each SearchTerm holds a unique normalizedText across the dictionary.
 */
public record SearchTerm(
        int id,
        String text,
        String normalizedText,
        int productId,
        TermType type
) {
    public SearchTerm {
        if (id <= 0) {
            throw new IllegalArgumentException("SearchTerm id must be positive");
        }
        Objects.requireNonNull(text, "text must not be null");
        Objects.requireNonNull(normalizedText, "normalizedText must not be null");
        Objects.requireNonNull(type, "type must not be null");
    }
}
