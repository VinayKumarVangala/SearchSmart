package com.searchsmart.service.intelligence;

import com.searchsmart.config.SearchSmartProperties;
import com.searchsmart.data.SearchDataStore;
import com.searchsmart.dto.SearchCandidate;
import com.searchsmart.model.Product;
import com.searchsmart.model.SearchTerm;
import com.searchsmart.model.SuggestionSource;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * Edit-distance typo correction fallback (Feature 10).
 *
 * Only runs when exact-prefix results fall below the configured threshold
 * and the query length is at least 3 characters, preventing expensive edit-distance
 * scans on ordinary prefix-rich keystrokes. Results are returned in a separate
 * "Did you mean?" group and never mixed into exact-prefix matches.
 */
@Service
public class TypoCorrectionService {

    private record TypoMatch(SearchTerm term, int distance, double popularity) {
    }

    private final SearchDataStore dataStore;
    private final ActivityStatsService activityStatsService;
    private final SearchSmartProperties properties;

    public TypoCorrectionService(
            SearchDataStore dataStore,
            ActivityStatsService activityStatsService,
            SearchSmartProperties properties
    ) {
        this.dataStore = dataStore;
        this.activityStatsService = activityStatsService;
        this.properties = properties;
    }

    public boolean shouldTrigger(String normalizedQuery, int exactCount) {
        String trimmed = normalizedQuery == null ? "" : normalizedQuery.trim();
        return trimmed.length() >= 3 && exactCount < properties.getTypo().getTriggerThreshold();
    }

    public List<SearchCandidate> findTypoSuggestions(String normalizedQuery, Set<Integer> excludeProductIds) {
        String query = normalizedQuery == null ? "" : normalizedQuery.trim();
        if (query.length() < 3) {
            return List.of();
        }
        int maxDist = properties.getTypo().getMaxEditDistance();
        int maxSuggestions = properties.getTypo().getMaxSuggestions();

        Comparator<TypoMatch> comparator = Comparator
                .comparingInt(TypoMatch::distance)
                .thenComparing(Comparator.comparingDouble(TypoMatch::popularity).reversed())
                .thenComparing(m -> m.term().normalizedText());

        PriorityQueue<TypoMatch> best = new PriorityQueue<>(comparator);
        List<SearchTerm> dictionary = dataStore.getDictionary();

        for (int i = 0; i < dictionary.size(); i++) {
            SearchTerm term = dictionary.get(i);
            String candidate = term.normalizedText();
            if (candidate.startsWith(query)) {
                continue;
            }
            // Compare against prefix slice of candidate of length within [qLen-maxDist, qLen+maxDist]
            // as well as full candidate when lengths are close
            int dist;
            if (Math.abs(candidate.length() - query.length()) <= maxDist) {
                dist = boundedLevenshtein(query, candidate, maxDist);
            } else if (candidate.length() > query.length()) {
                String prefixSlice = candidate.substring(0, Math.min(candidate.length(), query.length() + 1));
                dist = Math.min(
                        boundedLevenshtein(query, candidate.substring(0, query.length()), maxDist),
                        boundedLevenshtein(query, prefixSlice, maxDist)
                );
            } else {
                continue;
            }

            if (dist >= 1 && dist <= maxDist) {
                double pop = activityStatsService.getNormalizedPopularity(term.id());
                best.offer(new TypoMatch(term, dist, pop));
            }
        }

        Set<Integer> seenProducts = new HashSet<>(excludeProductIds);
        return best.stream()
                .sorted(comparator)
                .filter(m -> seenProducts.add(m.term().productId()))
                .limit(maxSuggestions)
                .map(m -> {
                    Product product = dataStore.getProduct(m.term().productId());
                    double confidence = Math.max(0.1, 1.0 - (m.distance() * 0.30));
                    return new SearchCandidate(
                            m.term().id(),
                            m.term().text(),
                            m.term().normalizedText(),
                            m.term().productId(),
                            product != null ? product.name() : m.term().text(),
                            product != null ? product.brand() : "Unknown",
                            product != null ? product.category() : "General",
                            product != null ? product.priceInr() : 0,
                            m.term().type(),
                            SuggestionSource.TYPO_CORRECTION,
                            Math.round(confidence * 1000.0) / 1000.0,
                            null,
                            "Typo fallback (edit distance " + m.distance() + ")",
                            m.distance()
                    );
                })
                .toList();
    }

    /**
     * Space-optimized Levenshtein Edit Distance with early termination when row minimum exceeds maxDist.
     */
    public static int boundedLevenshtein(String a, String b, int maxDist) {
        int lenA = a.length();
        int lenB = b.length();
        if (Math.abs(lenA - lenB) > maxDist) {
            return maxDist + 1;
        }
        int[] prev = new int[lenB + 1];
        int[] curr = new int[lenB + 1];
        for (int j = 0; j <= lenB; j++) {
            prev[j] = j;
        }
        for (int i = 1; i <= lenA; i++) {
            curr[0] = i;
            int rowMin = curr[0];
            char ca = a.charAt(i - 1);
            for (int j = 1; j <= lenB; j++) {
                int cost = (ca == b.charAt(j - 1)) ? 0 : 1;
                int val = Math.min(
                        Math.min(curr[j - 1] + 1, prev[j] + 1),
                        prev[j - 1] + cost
                );
                curr[j] = val;
                if (val < rowMin) {
                    rowMin = val;
                }
            }
            if (rowMin > maxDist) {
                return maxDist + 1;
            }
            int[] tmp = prev;
            prev = curr;
            curr = tmp;
        }
        return prev[lenB];
    }
}
