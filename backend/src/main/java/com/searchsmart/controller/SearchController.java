package com.searchsmart.controller;

import com.searchsmart.config.SearchSmartProperties;
import com.searchsmart.data.SearchDataStore;
import com.searchsmart.dto.CatalogSummary;
import com.searchsmart.dto.CompareSearchResponse;
import com.searchsmart.dto.MetricsSnapshot;
import com.searchsmart.dto.PagedTermsResponse;
import com.searchsmart.dto.SearchRequest;
import com.searchsmart.dto.SearchResponse;
import com.searchsmart.dto.SelectionRequest;
import com.searchsmart.dto.SelectionResponse;
import com.searchsmart.dto.UserProfileSummary;
import com.searchsmart.engine.LinearSearchEngine;
import com.searchsmart.engine.SmartSearchEngine;
import com.searchsmart.engine.SmartSearchIntelligence;
import com.searchsmart.metrics.MetricsCollector;
import com.searchsmart.model.SearchTerm;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Core SearchSmart REST API controller exposing all v1 search, catalogue,
 * selection, user-profile, and live metrics endpoints.
 */
@RestController
@RequestMapping("/api/v1")
public class SearchController {

    private final SearchDataStore dataStore;
    private final LinearSearchEngine linearSearchEngine;
    private final SmartSearchEngine smartSearchEngine;
    private final SmartSearchIntelligence intelligence;
    private final MetricsCollector metricsCollector;
    private final SearchSmartProperties properties;

    public SearchController(
            SearchDataStore dataStore,
            LinearSearchEngine linearSearchEngine,
            SmartSearchEngine smartSearchEngine,
            SmartSearchIntelligence intelligence,
            MetricsCollector metricsCollector,
            SearchSmartProperties properties
    ) {
        this.dataStore = dataStore;
        this.linearSearchEngine = linearSearchEngine;
        this.smartSearchEngine = smartSearchEngine;
        this.intelligence = intelligence;
        this.metricsCollector = metricsCollector;
        this.properties = properties;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        CatalogSummary summary = dataStore.getCatalogSummary();
        return Map.of(
                "status", summary != null && summary.ready() ? "UP" : "INITIALIZING",
                "service", "searchsmart-backend",
                "uniqueTermsLoaded", summary != null ? summary.uniqueTermCount() : 0,
                "timestamp", Instant.now().toString()
        );
    }

    @GetMapping("/catalog/summary")
    public CatalogSummary catalogSummary() {
        return dataStore.getCatalogSummary();
    }

    @GetMapping("/catalog/search-terms")
    public PagedTermsResponse searchTerms(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size, 100));
        List<SearchTerm> all = dataStore.getDictionary();
        int total = all.size();
        int totalPages = (int) Math.ceil((double) total / safeSize);
        int fromIndex = Math.min(safePage * safeSize, total);
        int toIndex = Math.min(fromIndex + safeSize, total);
        return new PagedTermsResponse(safePage, safeSize, total, totalPages, all.subList(fromIndex, toIndex));
    }

    @GetMapping("/search/linear")
    public SearchResponse searchLinear(
            @RequestParam("q") String query,
            @RequestParam(value = "limit", required = false) Integer limit,
            @RequestParam(value = "userId", required = false) String userId,
            @RequestParam(value = "sessionId", required = false) String sessionId
    ) {
        SearchRequest req = buildValidatedRequest(query, limit, userId, sessionId, false);
        return linearSearchEngine.search(req);
    }

    @GetMapping("/search/smart")
    public SearchResponse searchSmart(
            @RequestParam("q") String query,
            @RequestParam(value = "limit", required = false) Integer limit,
            @RequestParam(value = "userId", required = false) String userId,
            @RequestParam(value = "sessionId", required = false) String sessionId,
            @RequestParam(value = "incremental", defaultValue = "true") boolean incremental
    ) {
        SearchRequest req = buildValidatedRequest(query, limit, userId, sessionId, incremental);
        return smartSearchEngine.search(req);
    }

    @GetMapping("/search/compare")
    public CompareSearchResponse compareSearch(
            @RequestParam("q") String query,
            @RequestParam(value = "limit", required = false) Integer limit,
            @RequestParam(value = "userId", required = false) String userId,
            @RequestParam(value = "sessionId", required = false) String sessionId,
            @RequestParam(value = "incremental", defaultValue = "true") boolean incremental
    ) {
        SearchRequest linearReq = buildValidatedRequest(query, limit, userId, sessionId, false);
        SearchRequest smartReq = buildValidatedRequest(query, limit, userId, sessionId, incremental);

        SearchResponse linearResp = linearSearchEngine.search(linearReq);
        SearchResponse smartResp = smartSearchEngine.search(smartReq);

        long linearRetrieval = Math.max(1L, linearResp.metrics().retrievalNanos());
        long smartRetrieval = Math.max(1L, smartResp.metrics().retrievalNanos());
        long linearTotal = Math.max(1L, linearResp.metrics().latencyNanos());
        long smartTotal = Math.max(1L, smartResp.metrics().latencyNanos());

        double retrievalSpeedup = smartResp.metrics().cacheHit()
                ? (double) linearTotal / smartTotal
                : (double) linearRetrieval / smartRetrieval;
        double endToEndSpeedup = (double) linearTotal / smartTotal;

        String summaryNote = smartResp.metrics().cacheHit()
                ? "Smart engine served from user-safe LRU cache; Linear engine scanned all "
                + linearResp.metrics().termsScanned() + " terms."
                : "Linear scanned " + linearResp.metrics().termsScanned()
                + " terms vs Smart Trie visited " + smartResp.metrics().trieNodesVisited()
                + " nodes before applying smart ranking and enrichment.";

        return new CompareSearchResponse(
                linearReq.query(),
                linearReq.limit(),
                linearReq.userId(),
                linearResp,
                smartResp,
                new CompareSearchResponse.ComparisonSummary(
                        round2(retrievalSpeedup),
                        round2(endToEndSpeedup),
                        linearResp.metrics().termsScanned(),
                        smartResp.metrics().trieNodesVisited(),
                        linearResp.metrics().candidateCount(),
                        smartResp.metrics().candidateCount(),
                        smartResp.metrics().cacheHit(),
                        summaryNote
                )
        );
    }

    @PostMapping("/search/selection")
    public ResponseEntity<SelectionResponse> recordSelection(@Valid @RequestBody SelectionRequest request) {
        if (request.termId() != null && dataStore.getTerm(request.termId()) == null) {
            throw new IllegalArgumentException("Unknown termId: " + request.termId());
        }
        if (request.productId() != null && dataStore.getProduct(request.productId()) == null) {
            throw new IllegalArgumentException("Unknown productId: " + request.productId());
        }
        if (request.termId() == null && request.productId() == null && request.selectedParameterValueInr() == null) {
            throw new IllegalArgumentException("At least one of termId, productId, or selectedParameterValueInr is required");
        }
        return ResponseEntity.ok(intelligence.recordSelection(request));
    }

    @GetMapping("/users/{userId}/profile")
    public UserProfileSummary getUserProfile(@PathVariable String userId) {
        String safeUserId = (userId == null || userId.isBlank())
                ? properties.getSearch().getDefaultUserId()
                : userId.trim();
        return intelligence.getUserProfileSummary(safeUserId);
    }

    @GetMapping("/metrics/snapshot")
    public MetricsSnapshot metricsSnapshot(
            @RequestParam(value = "sessionId", required = false) String sessionId
    ) {
        return metricsCollector.snapshot(
                sessionId,
                intelligence.getCacheCurrentSize(),
                intelligence.getCacheMaxSize(),
                intelligence.getTopTrendingTerms(5),
                intelligence.getTopPopularTerms(5)
        );
    }

    @PostMapping("/metrics/reset")
    public Map<String, Object> resetMetrics(
            @RequestParam(value = "sessionId", required = false) String sessionId
    ) {
        metricsCollector.reset(sessionId);
        return Map.of(
                "reset", true,
                "timestamp", Instant.now().toString()
        );
    }

    private SearchRequest buildValidatedRequest(
            String query,
            Integer limit,
            String userId,
            String sessionId,
            boolean incremental
    ) {
        if (query == null) {
            throw new IllegalArgumentException("Query parameter 'q' is required");
        }
        int effectiveLimit = limit == null ? properties.getSearch().getDefaultLimit() : limit;
        if (effectiveLimit < 1 || effectiveLimit > properties.getSearch().getMaxLimit()) {
            throw new IllegalArgumentException(
                    "Parameter 'limit' must be between 1 and " + properties.getSearch().getMaxLimit()
            );
        }
        String effectiveUserId = (userId == null || userId.isBlank())
                ? properties.getSearch().getDefaultUserId()
                : userId.trim();
        return new SearchRequest(query, effectiveLimit, effectiveUserId, sessionId, incremental);
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
