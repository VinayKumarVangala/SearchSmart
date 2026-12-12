package com.searchsmart.engine;

import com.searchsmart.dto.SearchRequest;
import com.searchsmart.dto.SearchResponse;

/**
 * Common contract implemented by both LinearSearchEngine (Naive) and SmartSearchEngine (Optimised).
 */
public interface SearchEngine {

    String engineName();

    SearchResponse search(SearchRequest request);
}
