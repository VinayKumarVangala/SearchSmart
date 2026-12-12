package com.searchsmart.engine;

import com.searchsmart.data.SearchDataStore;
import com.searchsmart.dto.SearchCandidate;
import com.searchsmart.dto.SearchRequest;
import com.searchsmart.dto.SearchResponse;
import com.searchsmart.dto.SelectionRequest;
import com.searchsmart.dto.SelectionResponse;
import com.searchsmart.dto.UserProfileSummary;
import com.searchsmart.model.Product;
import com.searchsmart.model.SearchIntent;
import com.searchsmart.model.SearchTerm;
import com.searchsmart.model.SuggestionSource;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Default foundation implementation used before Member 2's SmartSearchIntelligence bean
 * is present. Performs exact-prefix product deduplication and Top-K truncation only —
 * no ranking weights, graph scoring, cache, typo correction, or personalisation.
 */
@Component
@ConditionalOnMissingBean(name = "smartSearchIntelligenceImpl")
public class FoundationSmartIntelligence implements SmartSearchIntelligence {

    private final SearchDataStore dataStore;

    public FoundationSmartIntelligence(SearchDataStore dataStore) {
        this.dataStore = dataStore;
    }

    @Override
    public Optional<SearchResponse> lookupCache(SearchRequest request, String normalizedQuery) {
        return Optional.empty();
    }

    @Override
    public void cacheResponse(SearchRequest request, String normalizedQuery, SearchResponse response) {
        // Foundation mode does not cache responses.
    }

    @Override
    public IntelligenceOutcome enrichAndRank(
            SearchRequest request,
            String normalizedQuery,
            List<SearchTerm> exactPrefixTerms
    ) {
        List<SearchCandidate> deduped = new ArrayList<>();
        Set<Integer> seenProductIds = new HashSet<>();

        for (SearchTerm term : exactPrefixTerms) {
            if (deduped.size() >= request.limit()) {
                break;
            }
            if (!seenProductIds.add(term.productId())) {
                continue;
            }
            Product product = dataStore.getProduct(term.productId());
            if (product == null) {
                continue;
            }
            deduped.add(new SearchCandidate(
                    term.id(),
                    term.text(),
                    term.normalizedText(),
                    product.id(),
                    product.name(),
                    product.brand(),
                    product.category(),
                    product.priceInr(),
                    term.type(),
                    SuggestionSource.EXACT_PREFIX_SMART,
                    1.0,
                    null,
                    "Trie exact-prefix match (deduplicated by product)",
                    null
            ));
        }

        return new IntelligenceOutcome(
                List.copyOf(deduped),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                null,
                false,
                "Foundation Trie exact-prefix retrieval (deduplicated by canonical product ID)."
        );
    }

    @Override
    public void recordSearchActivity(
            SearchRequest request,
            String normalizedQuery,
            List<SearchCandidate> returnedSuggestions,
            SearchIntent detectedIntent
    ) {
        // No-op in foundation mode.
    }

    @Override
    public SelectionResponse recordSelection(SelectionRequest request) {
        return new SelectionResponse(
                true,
                request.userId(),
                0L,
                request.termId(),
                request.productId(),
                request.selectedParameterValueInr(),
                "Selection acknowledged in foundation mode (intelligence persistence enabled in Member 2 module)."
        );
    }

    @Override
    public UserProfileSummary getUserProfileSummary(String userId) {
        return new UserProfileSummary(
                userId,
                0L,
                List.of(),
                Map.of(),
                Map.of(),
                Map.of(),
                false
        );
    }

    @Override
    public int getCacheCurrentSize() {
        return 0;
    }

    @Override
    public int getCacheMaxSize() {
        return 0;
    }

    @Override
    public List<String> getTopTrendingTerms(int limit) {
        return List.of();
    }

    @Override
    public List<String> getTopPopularTerms(int limit) {
        return List.of();
    }
}
