package com.searchsmart.dto;

import com.searchsmart.model.SearchTerm;

import java.util.List;

/**
 * Paginated debug response for inspecting indexed search terms without dumping all 10k+ terms.
 */
public record PagedTermsResponse(
        int page,
        int size,
        int totalTerms,
        int totalPages,
        List<SearchTerm> items
) {
}
