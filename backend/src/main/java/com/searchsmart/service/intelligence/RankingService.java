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
 * Performance design:
 * - Snapshots user profile counts and 1-hop graph affinities ONCE per query (zero per-candidate locks).
 * - Deduplicates by productId using lightweight scored tuples.
 * - Formats ScoreBreakdown & human-readable explanation strings ONLY for the final Top-K winners.
 */
@Service
public class RankingService {

    private record ScoredEntry(
            SearchTerm term,
            Product product,
            double prefixRel,
            double graphCtx,
            double userPref,
            double globalPop,
            double trending,
            double totalScore
    ) {
    }

    private final SearchDataStore dataStore;
    private final ActivityStatsService activityStatsService;
    private final RelationshipGraphService relationshipGraphService;
    private final SearchSmartProperties properties;

    public RankingService(
            SearchDataStore dataStore,
            ActivityStatsService activityStatsService,
            RelationshipGraphService relationshipGraphService,
            SearchSmartProperties properties
    ) {
        this.dataStore = dataStore;
        this.activityStatsService = activityStatsService;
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

        // Snapshot user preferences and graph affinities ONCE per query (no per-candidate locking)
        Map<Integer, Double> graphAffinities = relationshipGraphService.precomputeUserGraphAffinities(profile);
        Map<Integer, Integer> userProductCounts = profile != null ? profile.getProductCountsSnapshot() : Map.of();
        Map<String, Integer> userBrandCounts = profile != null ? profile.getBrandCountsSnapshot() : Map.of();
        Map<String, Integer> userCategoryCounts = profile != null ? profile.getCategoryCountsSnapshot() : Map.of();

        // Deduplicate by canonical productId, retaining the highest-scoring exact-prefix term per product
        Map<Integer, ScoredEntry> bestByProductId = new HashMap<>(Math.min(exactCandidates.size() * 2, 1024));

        for (int i = 0; i < exactCandidates.size(); i++) {
            SearchTerm term = exactCandidates.get(i);
            // Hard exact-prefix eligibility guard
            if (!term.normalizedText().startsWith(normalizedQuery)) {
                continue;
            }
            Product product = dataStore.getProduct(term.productId());
            if (product == null) {
                continue;
            }

            double prefixRel = computePrefixRelevance(normalizedQuery, term.normalizedText());
            double graphCtx = relationshipGraphService.getFastGraphContextScore(product.id(), graphAffinities);
            double userPref = computeFastUserPref(product, userProductCounts, userBrandCounts, userCategoryCounts);
            double globalPop = activityStatsService.getNormalizedPopularity(term.id());
            double trending = activityStatsService.getNormalizedTrending(term.id());

            double total = (wPrefix * prefixRel)
                    + (wGraph * graphCtx)
                    + (wHistory * userPref)
                    + (wFreq * globalPop)
                    + (0.05 * trending);

            ScoredEntry existing = bestByProductId.get(product.id());
            if (existing == null || total > existing.totalScore()) {
                bestByProductId.put(product.id(), new ScoredEntry(
                        term, product, prefixRel, graphCtx, userPref, globalPop, trending, total
                ));
            }
        }

        // Bounded min-heap PriorityQueue for Top-K selection (Feature 4)
        Comparator<ScoredEntry> minHeapComparator = Comparator
                .comparingDouble(ScoredEntry::totalScore)
                .thenComparing(e -> e.term().normalizedText(), Comparator.reverseOrder());

        PriorityQueue<ScoredEntry> topKHeap = new PriorityQueue<>(limit + 1, minHeapComparator);
        for (ScoredEntry entry : bestByProductId.values()) {
            topKHeap.offer(entry);
            if (topKHeap.size() > limit) {
                topKHeap.poll();
            }
        }

        // Materialize DTOs and formatted explanations ONLY for the Top-K winners
        List<ScoredEntry> winners = new ArrayList<>(topKHeap.size());
        while (!topKHeap.isEmpty()) {
            winners.add(topKHeap.poll());
        }
        Collections.reverse(winners);

        List<SearchCandidate> ranked = new ArrayList<>(winners.size());
        for (ScoredEntry e : winners) {
            ScoreBreakdown breakdown = new ScoreBreakdown(
                    round3(e.prefixRel()),
                    round3(e.graphCtx()),
                    round3(e.userPref()),
                    round3(e.globalPop()),
                    round3(e.trending()),
                    round3(e.totalScore())
            );
            String explanation = buildExplanation(e.product(), breakdown, profile);
            ranked.add(new SearchCandidate(
                    e.term().id(),
                    e.term().text(),
                    e.term().normalizedText(),
                    e.product().id(),
                    e.product().name(),
                    e.product().brand(),
                    e.product().category(),
                    e.product().priceInr(),
                    e.term().type(),
                    SuggestionSource.EXACT_PREFIX_SMART,
                    round3(e.totalScore()),
                    breakdown,
                    explanation,
                    null
            ));
        }
        return List.copyOf(ranked);
    }

    private static double computeFastUserPref(
            Product product,
            Map<Integer, Integer> productCounts,
            Map<String, Integer> brandCounts,
            Map<String, Integer> categoryCounts
    ) {
        if (productCounts.isEmpty() && brandCounts.isEmpty() && categoryCounts.isEmpty()) {
            return 0.0;
        }
        int prodHits = productCounts.getOrDefault(product.id(), 0);
        int brandHits = brandCounts.getOrDefault(product.brand(), 0);
        int catHits = categoryCounts.getOrDefault(product.category(), 0);
        if (prodHits == 0 && brandHits == 0 && catHits == 0) {
            return 0.0;
        }
        double raw = (prodHits * 0.50) + (brandHits * 0.30) + (catHits * 0.15);
        return Math.min(1.0, raw / 2.0);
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
