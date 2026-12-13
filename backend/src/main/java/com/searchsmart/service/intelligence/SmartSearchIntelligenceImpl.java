package com.searchsmart.service.intelligence;

import com.searchsmart.data.SearchDataStore;
import com.searchsmart.dto.SearchCandidate;
import com.searchsmart.dto.SearchRequest;
import com.searchsmart.dto.SearchResponse;
import com.searchsmart.dto.SelectionRequest;
import com.searchsmart.dto.SelectionResponse;
import com.searchsmart.dto.UserProfileSummary;
import com.searchsmart.engine.SmartSearchIntelligence;
import com.searchsmart.model.SearchIntent;
import com.searchsmart.model.SearchTerm;
import com.searchsmart.model.SuggestionSource;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Member 2 (Rahul) primary implementation of SmartSearchIntelligence.
 * Automatically replaces FoundationSmartIntelligence via Spring DI without modifying
 * any Member 1 foundation classes.
 */
@Service("smartSearchIntelligenceImpl")
public class SmartSearchIntelligenceImpl implements SmartSearchIntelligence {

    private final SearchDataStore dataStore;
    private final ActivityStatsService activityStatsService;
    private final UserProfileService userProfileService;
    private final RelationshipGraphService relationshipGraphService;
    private final RankingService rankingService;
    private final LruSearchCache lruSearchCache;
    private final TypoCorrectionService typoCorrectionService;
    private final IntentParser intentParser;
    private final ParameterSuggestionService parameterSuggestionService;

    public SmartSearchIntelligenceImpl(
            SearchDataStore dataStore,
            ActivityStatsService activityStatsService,
            UserProfileService userProfileService,
            RelationshipGraphService relationshipGraphService,
            RankingService rankingService,
            LruSearchCache lruSearchCache,
            TypoCorrectionService typoCorrectionService,
            IntentParser intentParser,
            ParameterSuggestionService parameterSuggestionService
    ) {
        this.dataStore = dataStore;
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
        UserProfile profile = userProfileService.getOrCreateProfile(request.userId());
        LruSearchCache.CacheKey key = new LruSearchCache.CacheKey(
                normalizedQuery,
                request.limit(),
                profile.getUserId(),
                profile.getProfileVersion()
        );
        return lruSearchCache.get(key);
    }

    @Override
    public void cacheResponse(SearchRequest request, String normalizedQuery, SearchResponse response) {
        UserProfile profile = userProfileService.getOrCreateProfile(request.userId());
        LruSearchCache.CacheKey key = new LruSearchCache.CacheKey(
                normalizedQuery,
                request.limit(),
                profile.getUserId(),
                profile.getProfileVersion()
        );
        lruSearchCache.put(key, response);
    }

    @Override
    public IntelligenceOutcome enrichAndRank(
            SearchRequest request,
            String normalizedQuery,
            List<SearchTerm> exactPrefixTerms
    ) {
        UserProfile profile = userProfileService.getOrCreateProfile(request.userId());

        // 1. Rank exact-prefix candidates using configurable weighted score + Top-K heap
        List<SearchCandidate> rankedExact = rankingService.rankExactPrefixCandidates(
                normalizedQuery,
                exactPrefixTerms,
                profile,
                request.limit()
        );

        // 2. Space-resilient & Typo/Sentence correction fallback when exact-prefix results are empty
        //    Corrected recommendations are promoted directly into the main Optimal Search list!
        boolean typoUsed = false;
        String correctedNotePrefix = null;
        String effectiveIntentQuery = normalizedQuery;
        List<SearchCandidate> typoSuggestions = List.of();

        if (typoCorrectionService.shouldTrigger(normalizedQuery, rankedExact.size())) {
            Optional<TypoCorrectionService.CorrectedQuery> resolved =
                    typoCorrectionService.resolveCorrectedPrefix(normalizedQuery);
            if (resolved.isPresent()) {
                TypoCorrectionService.CorrectedQuery cq = resolved.get();
                effectiveIntentQuery = cq.correctedPrefix();
                List<Integer> correctedIds = dataStore.getTrieIndex()
                        .findBoundedTopCandidates(cq.correctedPrefix())
                        .matchedTermIds();
                List<SearchTerm> correctedTerms = new ArrayList<>(correctedIds.size());
                for (int tid : correctedIds) {
                    SearchTerm t = dataStore.getTerm(tid);
                    if (t != null) correctedTerms.add(t);
                }
                List<SearchCandidate> rankedCorrected = rankingService.rankExactPrefixCandidates(
                        cq.correctedPrefix(),
                        correctedTerms,
                        profile,
                        request.limit()
                );
                if (!rankedCorrected.isEmpty()) {
                    List<SearchCandidate> promoted = new ArrayList<>(rankedCorrected.size());
                    for (SearchCandidate c : rankedCorrected) {
                        String tag = cq.editDistance() == 0
                                ? "Space-normalized → \"" + cq.correctedPrefix() + "\" • " + c.explanation()
                                : "Auto-corrected → \"" + cq.correctedPrefix() + "\" (edit dist " + cq.editDistance() + ") • " + c.explanation();
                        promoted.add(new SearchCandidate(
                                c.termId(),
                                c.text(),
                                c.normalizedText(),
                                c.productId(),
                                c.productName(),
                                c.brand(),
                                c.category(),
                                c.priceInr(),
                                c.termType(),
                                SuggestionSource.TYPO_CORRECTION,
                                c.score(),
                                c.scoreBreakdown(),
                                tag,
                                cq.editDistance()
                        ));
                    }
                    rankedExact = List.copyOf(promoted);
                    typoSuggestions = rankedExact;
                    typoUsed = true;
                    correctedNotePrefix = cq.editDistance() == 0
                            ? "Space-normalized \"" + normalizedQuery + "\" → \"" + cq.correctedPrefix() + "\""
                            : "Auto-corrected \"" + normalizedQuery + "\" → \"" + cq.correctedPrefix() + "\" (edit distance " + cq.editDistance() + ")";
                }
            }

            if (rankedExact.isEmpty()) {
                Set<Integer> exactProductIds = new HashSet<>();
                List<SearchCandidate> fallback = typoCorrectionService.findTypoSuggestions(normalizedQuery, exactProductIds);
                if (!fallback.isEmpty()) {
                    rankedExact = fallback;
                    typoSuggestions = fallback;
                    typoUsed = true;
                    correctedNotePrefix = "Typo-corrected suggestions for \"" + normalizedQuery + "\"";
                }
            }
        }

        // 3. Separate graph-based related product recommendations (never mixed into exact list)
        List<SearchCandidate> related = relationshipGraphService.findRelatedProducts(rankedExact, 4);

        // 4. Advanced extension: Intent-aware dynamic parameter autocomplete
        SearchIntent detectedIntent = intentParser.parse(effectiveIntentQuery).orElse(null);
        ParameterSuggestionService.ParameterCompletionResult paramResult = detectedIntent != null
                ? parameterSuggestionService.suggest(detectedIntent, profile)
                : new ParameterSuggestionService.ParameterCompletionResult(List.of(), List.of());

        String rankingNote = buildRankingNote(profile, detectedIntent, correctedNotePrefix);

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

    private static String buildRankingNote(UserProfile profile, SearchIntent intent, String correctedPrefix) {
        StringBuilder sb = new StringBuilder();
        if (correctedPrefix != null) {
            sb.append(correctedPrefix).append(" • ");
        }
        sb.append("Smart Search ranks candidates by prefix match, graph context, user preference, and popularity");
        if (profile != null && !"anonymous".equals(profile.getUserId())) {
            sb.append(" for '").append(profile.getUserId()).append("'");
        }
        if (intent != null) {
            sb.append(" • Budget intent: ").append(intent.category());
        }
        sb.append(".");
        return sb.toString();
    }
}
