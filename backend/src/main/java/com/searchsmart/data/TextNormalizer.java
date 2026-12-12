package com.searchsmart.data;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Deterministic text normalizer shared by the dictionary builder, Trie index,
 * LinearSearchEngine, and SmartSearchEngine so both engines enforce identical
 * exact-prefix matching semantics while preserving spaces for multi-word phrases.
 */
public final class TextNormalizer {

    private static final Pattern MULTI_SPACE = Pattern.compile("\\s+");

    private TextNormalizer() {
    }

    /**
     * Normalizes a query or indexed term:
     * - converts null to empty string
     * - trims leading/trailing whitespace
     * - lowercases using Locale.ROOT
     * - collapses repeated internal whitespace into a single ASCII space
     */
    public static String normalize(String input) {
        if (input == null) {
            return "";
        }
        String trimmed = input.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        return MULTI_SPACE.matcher(trimmed.toLowerCase(Locale.ROOT)).replaceAll(" ");
    }

    /**
     * Normalizes a live typing query while preserving a single trailing space
     * when the user is mid-phrase (e.g. "wireless " -> "wireless ").
     */
    public static String normalizeQuery(String input) {
        if (input == null) {
            return "";
        }
        boolean hasTrailingSpace = !input.isEmpty() && Character.isWhitespace(input.charAt(input.length() - 1));
        String core = normalize(input);
        if (core.isEmpty()) {
            return "";
        }
        return hasTrailingSpace ? core + " " : core;
    }
}
