package com.searchsmart.engine;

import com.searchsmart.dto.ParameterSuggestion;
import com.searchsmart.dto.SearchCandidate;
import com.searchsmart.dto.SearchRequest;
import com.searchsmart.dto.SearchResponse;
import com.searchsmart.dto.SelectionRequest;
import com.searchsmart.dto.SelectionResponse;
import com.searchsmart.dto.UserProfileSummary;
import com.searchsmart.model.SearchIntent;
import com.searchsmart.model.SearchTerm;

import java.util.List;
import java.util.Optional;

/**
 * Extension contract between Trie retrieval and the smart intelligence layer (ranking, personalisation, relationship graph, LRU cache,
 * typo correction, activity stats/trending, and intent parameter completion).
 *
 * {@link FoundationSmartIntelligence} is a minimal fallback annotated with
 * {@code @ConditionalOnMissingBean}; {@code SmartSearchIntelligenceImpl} supplies the
 * full implementation and replaces it through Spring dependency injection.
 */
public interface SmartSearchIntelligence {

    record IntelligenceOutcome(
            List<SearchCandidate> rankedExactSuggestions,
            List<SearchCandidate> relatedSuggestions,
            List<SearchCandidate> typoSuggestions,
            List<ParameterSuggestion> strictParameterSuggestions,
            List<ParameterSuggestion> flexibleParameterSuggestions,
            SearchIntent detectedIntent,
            boolean typoFallbackUsed,
            String rankingNote
    ) {
    }

    Optional<SearchResponse> lookupCache(SearchRequest request, String normalizedQuery);

    void cacheResponse(SearchRequest request, String normalizedQuery, SearchResponse response);

    IntelligenceOutcome enrichAndRank(
            SearchRequest request,
            String normalizedQuery,
            List<SearchTerm> exactPrefixTerms
    );

    void recordSearchActivity(
            SearchRequest request,
            String normalizedQuery,
            List<SearchCandidate> returnedSuggestions,
            SearchIntent detectedIntent
    );

    SelectionResponse recordSelection(SelectionRequest request);

    UserProfileSummary getUserProfileSummary(String userId);

    int getCacheCurrentSize();

    int getCacheMaxSize();

    List<String> getTopTrendingTerms(int limit);

    List<String> getTopPopularTerms(int limit);
}
