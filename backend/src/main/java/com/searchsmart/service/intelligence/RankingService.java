package com.searchsmart.service.intelligence;

import com.searchsmart.config.SearchSmartProperties;
import com.searchsmart.data.SearchDataStore;
import com.searchsmart.dto.ScoreBreakdown;
import com.searchsmart.dto.SearchCandidate;
import com.searchsmart.model.Product;
import com.searchsmart.model.SearchTerm;
import com.searchsmart.model.SuggestionSource;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Exact-prefix ranking and bounded Top-K PriorityQueue selector.
 *
 * Formula (configurable tuning weights, NOT probabilities):
 *   score = wPrefix * prefixRelevance + wGraph * graphContext
 *         + wHistory * userPreference + wFrequency * globalPopularity + 0.05 * trendingBoost
 *
 * Hard invariant: exact-prefix eligibility is strictly enforced — non-matching items can never enter.
 */
@Service
public class RankingService {

    private final SearchDataStore dataStore;
    private final ActivityStatsService activityStatsService;
    private final UserProfileService userProfileService;
    private final RelationshipGraphService relationshipGraphService;
    private final SearchSmartProperties properties;

    public RankingService(
            SearchDataStore dataStore,
            ActivityStatsService activityStatsService,
            UserProfileService userProfileService,
            RelationshipGraphService relationshipGraphService,
            SearchSmartProperties properties
    ) {
        this.dataStore = dataStore;
        this.activityStatsService = activityStatsService;
        this.userProfileService = userProfileService;
        this.relationshipGraphService = relationshipGraphService;
        this.properties = properties;
    }

    public List<SearchCandidate> rankExactPrefixCandidates(
            String normalizedQuery,
            List<SearchTerm> exactCandidates,
            UserProfile profile,
            int limit
    ) {
        if (exactCandidates.isEmpty() || limit <= 0) {
            return List.of();
        }

        double wPrefix = properties.getRanking().getPrefixWeight();
        double wGraph = properties.getRanking().getGraphWeight();
        double wHistory = properties.getRanking().getHistoryWeight();
        double wFreq = properties.getRanking().getFrequencyWeight();

        // Deduplicate by canonical productId, retaining the highest-scoring exact-prefix term per product
        Map<Integer, SearchCandidate> bestByProductId = new HashMap<>();

        for (SearchTerm term : exactCandidates) {
            // Hard exact-prefix eligibility guard
            if (!term.normalizedText().startsWith(normalizedQuery)) {
                continue;
            }
            Product product = dataStore.getProduct(term.productId());
            if (product == null) {
                continue;
            }

            double prefixRel = computePrefixRelevance(normalizedQuery, term.normalizedText());
            double graphCtx = relationshipGraphService.computeGraphContextScore(product.id(), profile);
            double userPref = userProfileService.computeUserPreferenceScore(profile, product);
            double globalPop = activityStatsService.getNormalizedPopularity(term.id());
            double trending = activityStatsService.getNormalizedTrending(term.id());

            double total = (wPrefix * prefixRel)
                    + (wGraph * graphCtx)
                    + (wHistory * userPref)
                    + (wFreq * globalPop)
                    + (0.05 * trending);

            ScoreBreakdown breakdown = new ScoreBreakdown(
                    round3(prefixRel),
                    round3(graphCtx),
                    round3(userPref),
                    round3(globalPop),
                    round3(trending),
                    round3(total)
            );

            String explanation = buildExplanation(product, breakdown, profile);

            SearchCandidate candidate = new SearchCandidate(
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
                    round3(total),
                    breakdown,
                    explanation,
                    null
            );

            bestByProductId.merge(product.id(), candidate, (existing, challenger) ->
                    challenger.score() > existing.score() ? challenger : existing
            );
        }

        // Bounded min-heap PriorityQueue for Top-K selection (Feature 4)
        Comparator<SearchCandidate> minHeapComparator = Comparator
                .comparingDouble(SearchCandidate::score)
                .thenComparing(SearchCandidate::normalizedText, Comparator.reverseOrder());

        PriorityQueue<SearchCandidate> topKHeap = new PriorityQueue<>(limit + 1, minHeapComparator);
        for (SearchCandidate candidate : bestByProductId.values()) {
            topKHeap.offer(candidate);
            if (topKHeap.size() > limit) {
                topKHeap.poll();
            }
        }

        List<SearchCandidate> ranked = new ArrayList<>(topKHeap.size());
        while (!topKHeap.isEmpty()) {
            ranked.add(topKHeap.poll());
        }
        Collections.reverse(ranked);
        return List.copyOf(ranked);
    }

    private static double computePrefixRelevance(String normalizedQuery, String normalizedTerm) {
        if (normalizedTerm.equals(normalizedQuery)) {
            return 1.0;
        }
        double coverage = (double) normalizedQuery.length() / Math.max(1, normalizedTerm.length());
        boolean wordBoundaryBonus = normalizedTerm.length() > normalizedQuery.length()
                && normalizedTerm.charAt(normalizedQuery.length()) == ' ';
        return Math.min(1.0, 0.45 + (0.50 * coverage) + (wordBoundaryBonus ? 0.08 : 0.0));
    }

    private static String buildExplanation(Product product, ScoreBreakdown b, UserProfile profile) {
        StringBuilder sb = new StringBuilder();
        sb.append("Prefix ").append(String.format("%.2f", b.prefixRelevance()));
        if (b.userPreference() > 0.05 && profile != null) {
            sb.append(" • Personalised (").append(product.brand()).append("/").append(product.category())
                    .append(" ").append(String.format("%.2f", b.userPreference())).append(")");
        }
        if (b.graphContext() > 0.30) {
            sb.append(" • Graph ").append(String.format("%.2f", b.graphContext()));
        }
        if (b.globalPopularity() > 0.05) {
            sb.append(" • Popularity ").append(String.format("%.2f", b.globalPopularity()));
        }
        if (b.trendingBoost() > 0.20) {
            sb.append(" • Trending");
        }
        return sb.toString();
    }

    private static double round3(double v) {
        return Math.round(v * 1000.0) / 1000.0;
    }
}
