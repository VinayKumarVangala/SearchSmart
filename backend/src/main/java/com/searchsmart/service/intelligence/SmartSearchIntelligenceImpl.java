package com.searchsmart.service.intelligence;

import com.searchsmart.dto.SearchCandidate;
import com.searchsmart.dto.SearchRequest;
import com.searchsmart.dto.SearchResponse;
import com.searchsmart.dto.SelectionRequest;
import com.searchsmart.dto.SelectionResponse;
import com.searchsmart.dto.UserProfileSummary;
import com.searchsmart.engine.SmartSearchIntelligence;
import com.searchsmart.model.SearchIntent;
import com.searchsmart.model.SearchTerm;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Smart search intelligence wired through the foundation search engine's SPI.
 */
@Service("smartSearchIntelligenceImpl")
public class SmartSearchIntelligenceImpl implements SmartSearchIntelligence {

    private final ActivityStatsService activityStatsService;
    private final UserProfileService userProfileService;
    private final RelationshipGraphService relationshipGraphService;
    private final RankingService rankingService;
    private final LruSearchCache lruSearchCache;
    private final TypoCorrectionService typoCorrectionService;
    private final IntentParser intentParser;
    private final ParameterSuggestionService parameterSuggestionService;
    // The synchronous engine's SPI splits cache lookup and response storage.
    private final ThreadLocal<LruSearchCache.CacheKey> pendingCacheKey = new ThreadLocal<>();

    public SmartSearchIntelligenceImpl(
            ActivityStatsService activityStatsService,
            UserProfileService userProfileService,
            RelationshipGraphService relationshipGraphService,
            RankingService rankingService,
            LruSearchCache lruSearchCache,
            TypoCorrectionService typoCorrectionService,
            IntentParser intentParser,
            ParameterSuggestionService parameterSuggestionService
    ) {
        this.activityStatsService = activityStatsService;
        this.userProfileService = userProfileService;
        this.relationshipGraphService = relationshipGraphService;
        this.rankingService = rankingService;
        this.lruSearchCache = lruSearchCache;
        this.typoCorrectionService = typoCorrectionService;
        this.intentParser = intentParser;
        this.parameterSuggestionService = parameterSuggestionService;
    }

    @Override
    public Optional<SearchResponse> lookupCache(SearchRequest request, String normalizedQuery) {
        pendingCacheKey.remove();
        var key = cacheKey(request, normalizedQuery);
        var cached = lruSearchCache.get(key);
        if (cached.isEmpty()) {
            pendingCacheKey.set(key);
        }
        return cached;
    }

    private LruSearchCache.CacheKey cacheKey(SearchRequest request, String normalizedQuery) {
        UserProfile profile = userProfileService.getOrCreateProfile(request.userId());
        return new LruSearchCache.CacheKey(
                normalizedQuery,
                request.limit(),
                profile.getUserId(),
                profile.getProfileVersion()
        );
    }

    @Override
    public void cacheResponse(SearchRequest request, String normalizedQuery, SearchResponse response) {
        var originalKey = pendingCacheKey.get();
        pendingCacheKey.remove();
        if (originalKey != null && originalKey.equals(cacheKey(request, normalizedQuery))) {
            lruSearchCache.put(originalKey, response);
        }
    }

    @Override
    public IntelligenceOutcome enrichAndRank(
            SearchRequest request,
            String normalizedQuery,
            List<SearchTerm> exactPrefixTerms
    ) {
        UserProfile profile = userProfileService.getOrCreateProfile(request.userId());

        // 1. Rank strictly exact-prefix candidates using configurable weighted score + Top-K heap
        List<SearchCandidate> rankedExact = rankingService.rankExactPrefixCandidates(
                normalizedQuery,
                exactPrefixTerms,
                profile,
                request.limit()
        );

        // 2. Separate graph-based related product recommendations (never injected into exact list)
        List<SearchCandidate> related = relationshipGraphService.findRelatedProducts(rankedExact, 4);

        // 3. Conditional Edit-Distance typo fallback ONLY when exact results are insufficient
        boolean typoUsed = false;
        List<SearchCandidate> typoSuggestions = List.of();
        if (typoCorrectionService.shouldTrigger(normalizedQuery, rankedExact.size())) {
            Set<Integer> exactProductIds = new HashSet<>();
            rankedExact.forEach(c -> exactProductIds.add(c.productId()));
            typoSuggestions = typoCorrectionService.findTypoSuggestions(normalizedQuery, exactProductIds);
            typoUsed = !typoSuggestions.isEmpty();
        }

        // 4. Advanced extension: Intent-aware dynamic parameter autocomplete
        SearchIntent detectedIntent = intentParser.parse(normalizedQuery).orElse(null);
        ParameterSuggestionService.ParameterCompletionResult paramResult = detectedIntent != null
                ? parameterSuggestionService.suggest(detectedIntent, profile)
                : new ParameterSuggestionService.ParameterCompletionResult(List.of(), List.of());

        String rankingNote = buildRankingNote(profile, detectedIntent, typoUsed);

        return new IntelligenceOutcome(
                rankedExact,
                related,
                typoSuggestions,
                paramResult.strictPrefixCompletions(),
                paramResult.flexibleAlternatives(),
                detectedIntent,
                typoUsed,
                rankingNote
        );
    }

    @Override
    public void recordSearchActivity(
            SearchRequest request,
            String normalizedQuery,
            List<SearchCandidate> returnedSuggestions,
            SearchIntent detectedIntent
    ) {
        if (!returnedSuggestions.isEmpty()) {
            activityStatsService.recordSearchHit(returnedSuggestions.get(0).termId());
        }
        // Record typed parameter as weaker evidence if user entered a complete budget number
        if (detectedIntent != null && detectedIntent.numericPrefix() != null && detectedIntent.numericPrefix().length() >= 2) {
            try {
                int parsed = Integer.parseInt(detectedIntent.numericPrefix());
                int scaled = "K".equalsIgnoreCase(detectedIntent.unit()) ? parsed * 1000 : parsed;
                if (scaled >= 200) {
                    userProfileService.recordTypedParameter(request.userId(), detectedIntent.category(), scaled);
                }
            } catch (NumberFormatException ignored) {
                // Ignore non-numeric fragments
            }
        }
    }

    @Override
    public SelectionResponse recordSelection(SelectionRequest request) {
        if (request.termId() != null) {
            activityStatsService.recordSelection(request.termId());
        }
        UserProfile updated = userProfileService.recordSelection(
                request.userId(),
                request.termId(),
                request.productId(),
                request.parameterCategory(),
                request.selectedParameterValueInr()
        );
        return new SelectionResponse(
                true,
                updated.getUserId(),
                updated.getProfileVersion(),
                request.termId(),
                request.productId(),
                request.selectedParameterValueInr(),
                "Selection recorded; shared stats updated and user profileVersion incremented to "
                        + updated.getProfileVersion() + " (invalidating prior personalised cache entries)."
        );
    }

    @Override
    public UserProfileSummary getUserProfileSummary(String userId) {
        return userProfileService.toSummary(userId);
    }

    @Override
    public int getCacheCurrentSize() {
        return lruSearchCache.size();
    }

    @Override
    public int getCacheMaxSize() {
        return lruSearchCache.maxEntries();
    }

    @Override
    public List<String> getTopTrendingTerms(int limit) {
        return activityStatsService.getTopTrendingTerms(limit);
    }

    @Override
    public List<String> getTopPopularTerms(int limit) {
        return activityStatsService.getTopPopularTerms(limit);
    }

    private static String buildRankingNote(UserProfile profile, SearchIntent intent, boolean typoUsed) {
        StringBuilder sb = new StringBuilder("Optimised Smart Search ranks exact-prefix Trie candidates by ");
        sb.append("prefix relevance (0.40), graph context (0.25), user preference (0.20), and global popularity (0.15)");
        if (profile != null && !"anonymous".equals(profile.getUserId())) {
            sb.append(" for user '").append(profile.getUserId()).append("' (v").append(profile.getProfileVersion()).append(")");
        }
        if (intent != null) {
            sb.append(" • Budget intent detected (").append(intent.category()).append(")");
        }
        if (typoUsed) {
            sb.append(" • Typo fallback activated");
        }
        sb.append(".");
        return sb.toString();
    }
}
