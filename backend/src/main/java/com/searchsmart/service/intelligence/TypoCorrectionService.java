package com.searchsmart.service.intelligence;

import com.searchsmart.config.SearchSmartProperties;
import com.searchsmart.data.SearchDataStore;
import com.searchsmart.dto.SearchCandidate;
import com.searchsmart.model.Product;
import com.searchsmart.model.SearchTerm;
import com.searchsmart.model.SuggestionSource;
import com.searchsmart.model.TermType;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * Space-resilient, Damerau-Levenshtein typo & sentence correction service (Feature 10).
 *
 * Handles:
 * 1. Arbitrary extra/missing spaces (e.g., "S A M   S U N G" -> "samsung", "SAM SNG" -> "samsung",
 *    "M I     C S R" -> "microsoft").
 * 2. Adjacent transpositions & typos via Damerau-Levenshtein distance ("snyo" -> "sony", "wirelesz" -> "wireless").
 * 3. Multi-word sentence typos via per-token correction ("samsng fridg" -> "samsung fridge").
 *
 * Only runs when exact-prefix results are below threshold (default 1 = zero exact matches),
 * adding zero overhead to normal exact-prefix queries.
 */
@Service
public class TypoCorrectionService {

    public record CorrectedQuery(String correctedPrefix, int editDistance, String method) {
    }

    private record TypoMatch(SearchTerm term, int distance, int typePriority, double popularity) {
    }

    private final SearchDataStore dataStore;
    private final ActivityStatsService activityStatsService;
    private final SearchSmartProperties properties;
    private volatile Map<Character, List<SearchTerm>> termsByFirstChar = Map.of();
    private volatile Map<Character, List<SearchTerm>> singleWordByFirstChar = Map.of();

    public TypoCorrectionService(
            SearchDataStore dataStore,
            ActivityStatsService activityStatsService,
            SearchSmartProperties properties
    ) {
        this.dataStore = dataStore;
        this.activityStatsService = activityStatsService;
        this.properties = properties;
    }

    @PostConstruct
    public void buildFirstCharBucketsOnce() {
        List<SearchTerm> dict = dataStore.getDictionary();
        if (dict.isEmpty()) {
            return;
        }
        Map<Character, List<SearchTerm>> buckets = new HashMap<>(64);
        Map<Character, List<SearchTerm>> singleBuckets = new HashMap<>(64);
        for (int i = 0; i < dict.size(); i++) {
            SearchTerm term = dict.get(i);
            String norm = term.normalizedText();
            if (!norm.isEmpty()) {
                char lead = norm.charAt(0);
                buckets.computeIfAbsent(lead, k -> new ArrayList<>()).add(term);
                if (norm.indexOf(' ') < 0) {
                    singleBuckets.computeIfAbsent(lead, k -> new ArrayList<>()).add(term);
                }
            }
        }
        Map<Character, List<SearchTerm>> immutableAll = new HashMap<>(buckets.size() * 2);
        buckets.forEach((k, v) -> immutableAll.put(k, List.copyOf(v)));
        Map<Character, List<SearchTerm>> immutableSingle = new HashMap<>(singleBuckets.size() * 2);
        singleBuckets.forEach((k, v) -> immutableSingle.put(k, List.copyOf(v)));

        this.termsByFirstChar = Collections.unmodifiableMap(immutableAll);
        this.singleWordByFirstChar = Collections.unmodifiableMap(immutableSingle);
    }

    public boolean shouldTrigger(String normalizedQuery, int exactCount) {
        String trimmed = normalizedQuery == null ? "" : normalizedQuery.trim();
        String compact = trimmed.replace(" ", "");
        return compact.length() >= 3 && exactCount < properties.getTypo().getTriggerThreshold();
    }

    /**
     * Resolves broken spacing ("S A M   S U N G", "SAM SNG", "M I     C S R") or misspelled
     * words/sentences ("samsng fridg", "wirelesz headpones") to the best canonical searchable prefix.
     */
    public Optional<CorrectedQuery> resolveCorrectedPrefix(String normalizedQuery) {
        String query = normalizedQuery == null ? "" : normalizedQuery.trim();
        if (query.isEmpty()) {
            return Optional.empty();
        }
        if (termsByFirstChar.isEmpty() && !dataStore.getDictionary().isEmpty()) {
            buildFirstCharBucketsOnce();
        }

        String compact = query.replace(" ", "");
        if (compact.length() < 3) {
            return Optional.empty();
        }

        // 1. Exact Trie hit after removing broken spaces ("s a m   s u n g" -> "samsung", "f r i d g e" -> "fridge")
        if (!compact.equals(query)) {
            var compactHit = dataStore.getTrieIndex().findBoundedTopCandidates(compact);
            if (!compactHit.matchedTermIds().isEmpty()) {
                return Optional.of(new CorrectedQuery(compact, 0, "space-normalized"));
            }
        }

        // 2. Multi-word sentence token-by-token correction ("samsng fridg" -> "samsung fridge")
        String[] tokens = query.split(" ");
        boolean looksLikeSpacedLetters = isSpacedOutSingleWord(tokens);
        if (tokens.length >= 2 && !looksLikeSpacedLetters) {
            StringBuilder rebuilt = new StringBuilder();
            int totalDist = 0;
            boolean anyChanged = false;
            boolean allValid = true;
            for (int i = 0; i < tokens.length; i++) {
                String tok = tokens[i];
                if (i > 0) rebuilt.append(' ');
                if (tok.length() <= 2 || tok.chars().allMatch(Character::isDigit)) {
                    rebuilt.append(tok);
                    continue;
                }
                if (!dataStore.getTrieIndex().findBoundedTopCandidates(tok).matchedTermIds().isEmpty()) {
                    rebuilt.append(tok);
                } else {
                    Optional<TypoMatch> fixed = findBestSingleWordMatch(tok, 2);
                    if (fixed.isPresent()) {
                        rebuilt.append(fixed.get().term().normalizedText());
                        totalDist += fixed.get().distance();
                        anyChanged = true;
                    } else {
                        allValid = false;
                        break;
                    }
                }
            }
            if (allValid && anyChanged) {
                String candidateSentence = rebuilt.toString();
                if (!dataStore.getTrieIndex().findBoundedTopCandidates(candidateSentence).matchedTermIds().isEmpty()) {
                    return Optional.of(new CorrectedQuery(candidateSentence, Math.max(1, totalDist), "sentence-corrected"));
                }
            }
        }

        // 3. Space-compacted Damerau-Levenshtein match against single-word brands/items
        //    Handles "SAM SNG" -> "samsng" -> "samsung" (dist 1) AND "M I     C S R" -> "micsr" -> "microsoft" (dist 2)!
        Optional<TypoMatch> bestCompact = findBestSingleWordMatch(compact, properties.getTypo().getMaxEditDistance());
        if (bestCompact.isPresent()) {
            String resolved = bestCompact.get().term().normalizedText();
            String method = compact.equals(query) ? "typo-corrected" : "space+typo-corrected";
            return Optional.of(new CorrectedQuery(resolved, bestCompact.get().distance(), method));
        }

        return Optional.empty();
    }

    public List<SearchCandidate> findTypoSuggestions(String normalizedQuery, Set<Integer> excludeProductIds) {
        String query = normalizedQuery == null ? "" : normalizedQuery.trim();
        String compact = query.replace(" ", "");
        if (compact.length() < 3) {
            return List.of();
        }
        if (termsByFirstChar.isEmpty() && !dataStore.getDictionary().isEmpty()) {
            buildFirstCharBucketsOnce();
        }

        String probe = (query.contains(" ") && isSpacedOutSingleWord(query.split(" "))) ? compact : query;
        int maxDist = properties.getTypo().getMaxEditDistance();
        int maxSuggestions = properties.getTypo().getMaxSuggestions();

        Comparator<TypoMatch> comparator = Comparator
                .comparingInt(TypoMatch::distance)
                .thenComparingInt(TypoMatch::typePriority)
                .thenComparing(Comparator.comparingDouble(TypoMatch::popularity).reversed())
                .thenComparing(m -> m.term().normalizedText());

        PriorityQueue<TypoMatch> best = new PriorityQueue<>(comparator);
        scanBucket(termsByFirstChar.getOrDefault(probe.charAt(0), List.of()), probe, maxDist, best);

        if (best.size() < maxSuggestions && probe.length() >= 2 && probe.charAt(1) != probe.charAt(0)) {
            scanBucket(termsByFirstChar.getOrDefault(probe.charAt(1), List.of()), probe, maxDist, best);
        }

        if (best.isEmpty() && !probe.equals(compact)) {
            scanBucket(termsByFirstChar.getOrDefault(compact.charAt(0), List.of()), compact, maxDist, best);
        }

        if (best.isEmpty()) {
            return List.of();
        }

        Set<Integer> seenProducts = new HashSet<>(excludeProductIds);
        List<SearchCandidate> results = new ArrayList<>(maxSuggestions);
        while (!best.isEmpty() && results.size() < maxSuggestions) {
            TypoMatch m = best.poll();
            if (!seenProducts.add(m.term().productId())) {
                continue;
            }
            Product product = dataStore.getProduct(m.term().productId());
            double confidence = Math.max(0.1, 1.0 - (m.distance() * 0.25));
            results.add(new SearchCandidate(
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
                    "Auto-corrected (edit distance " + m.distance() + ")",
                    m.distance()
            ));
        }
        return List.copyOf(results);
    }

    private Optional<TypoMatch> findBestSingleWordMatch(String token, int maxDist) {
        if (token.length() < 3) {
            return Optional.empty();
        }
        List<SearchTerm> bucket = singleWordByFirstChar.getOrDefault(token.charAt(0), List.of());
        TypoMatch best = searchSingleBucket(bucket, token, maxDist, null);

        if (best == null && token.length() >= 2 && token.charAt(1) != token.charAt(0)) {
            List<SearchTerm> sec = singleWordByFirstChar.getOrDefault(token.charAt(1), List.of());
            best = searchSingleBucket(sec, token, maxDist, null);
        }
        return Optional.ofNullable(best);
    }

    private TypoMatch searchSingleBucket(List<SearchTerm> bucket, String token, int maxDist, TypoMatch currentBest) {
        TypoMatch best = currentBest;
        int qLen = token.length();
        for (int i = 0; i < bucket.size(); i++) {
            SearchTerm term = bucket.get(i);
            String cand = term.normalizedText();
            int cLen = cand.length();
            if (cLen < Math.max(3, qLen - maxDist)) {
                continue;
            }
            int dist;
            if (Math.abs(cLen - qLen) <= maxDist) {
                dist = damerauLevenshtein(token, cand, cLen, maxDist);
            } else if (cLen > qLen) {
                int dExact = damerauLevenshtein(token, cand, qLen, maxDist);
                int dPlus = damerauLevenshtein(token, cand, Math.min(cLen, qLen + 1), maxDist);
                dist = Math.min(dExact, dPlus);
                // Require strong prefix character overlap when comparing against a longer word prefix
                if (dist == maxDist && qLen >= 4 && countCommonChars(token, cand, Math.min(cLen, qLen + 2)) < qLen - 1) {
                    continue;
                }
            } else {
                continue;
            }

            if (dist <= maxDist) {
                int typePri = termTypePriority(term.type());
                double pop = activityStatsService.getNormalizedPopularity(term.id());
                TypoMatch challenger = new TypoMatch(term, dist, typePri, pop);
                if (best == null || isBetterMatch(challenger, best)) {
                    best = challenger;
                }
            }
        }
        return best;
    }

    private void scanBucket(List<SearchTerm> bucket, String query, int maxDist, PriorityQueue<TypoMatch> best) {
        int qLen = query.length();
        for (int i = 0; i < bucket.size(); i++) {
            SearchTerm term = bucket.get(i);
            String candidate = term.normalizedText();
            int cLen = candidate.length();
            if (cLen < qLen - maxDist || candidate.startsWith(query)) {
                continue;
            }

            int dist;
            if (Math.abs(cLen - qLen) <= maxDist) {
                dist = damerauLevenshtein(query, candidate, cLen, maxDist);
            } else {
                dist = damerauLevenshtein(query, candidate, qLen, maxDist);
                if (dist > 1 && cLen > qLen) {
                    int dPlus = damerauLevenshtein(query, candidate, qLen + 1, maxDist);
                    if (dPlus < dist) {
                        dist = dPlus;
                    }
                }
            }

            if (dist >= 1 && dist <= maxDist) {
                double pop = activityStatsService.getNormalizedPopularity(term.id());
                best.offer(new TypoMatch(term, dist, termTypePriority(term.type()), pop));
            }
        }
    }

    private static boolean isSpacedOutSingleWord(String[] tokens) {
        if (tokens.length < 2) {
            return false;
        }
        int shortTokens = 0;
        for (String t : tokens) {
            if (t.length() <= 3) {
                shortTokens++;
            }
        }
        // e.g. "m i c s r" (all 1-char) or "sam sng" (both <= 3 chars)
        return shortTokens == tokens.length || (tokens.length >= 3 && shortTokens >= tokens.length - 1);
    }

    private static int termTypePriority(TermType type) {
        return switch (type) {
            case BRAND -> 0;
            case CATEGORY -> 1;
            case ALIAS -> 2;
            case PHRASE -> 3;
            case PRODUCT -> 4;
        };
    }

    private static boolean isBetterMatch(TypoMatch a, TypoMatch b) {
        if (a.distance() != b.distance()) {
            return a.distance() < b.distance();
        }
        if (a.typePriority() != b.typePriority()) {
            return a.typePriority() < b.typePriority();
        }
        if (Double.compare(a.popularity(), b.popularity()) != 0) {
            return a.popularity() > b.popularity();
        }
        return a.term().normalizedText().compareTo(b.term().normalizedText()) < 0;
    }

    private static int countCommonChars(String a, String b, int lenB) {
        int[] freq = new int[128];
        for (int i = 0; i < lenB; i++) {
            char c = b.charAt(i);
            if (c < 128) freq[c]++;
        }
        int common = 0;
        for (int i = 0; i < a.length(); i++) {
            char c = a.charAt(i);
            if (c < 128 && freq[c] > 0) {
                freq[c]--;
                common++;
            }
        }
        return common;
    }

    /**
     * Optimal String Alignment (Damerau-Levenshtein) distance with early-exit bound.
     * Treats adjacent character transpositions (e.g. "snyo" -> "sony", "micsr" -> "micros") as 1 edit.
     */
    private static int damerauLevenshtein(String a, String b, int lenB, int maxDist) {
        int lenA = a.length();
        if (Math.abs(lenA - lenB) > maxDist) {
            return maxDist + 1;
        }
        int[][] dp = new int[lenA + 1][lenB + 1];
        for (int i = 0; i <= lenA; i++) dp[i][0] = i;
        for (int j = 0; j <= lenB; j++) dp[0][j] = j;

        for (int i = 1; i <= lenA; i++) {
            int rowMin = Integer.MAX_VALUE;
            char ca = a.charAt(i - 1);
            for (int j = 1; j <= lenB; j++) {
                char cb = b.charAt(j - 1);
                int cost = (ca == cb) ? 0 : 1;
                int val = Math.min(
                        Math.min(dp[i - 1][j] + 1, dp[i][j - 1] + 1),
                        dp[i - 1][j - 1] + cost
                );
                if (i > 1 && j > 1 && ca == b.charAt(j - 2) && a.charAt(i - 2) == cb) {
                    val = Math.min(val, dp[i - 2][j - 2] + 1);
                }
                dp[i][j] = val;
                if (val < rowMin) rowMin = val;
            }
            if (rowMin > maxDist) {
                return maxDist + 1;
            }
        }
        return dp[lenA][lenB];
    }

    public static int boundedLevenshtein(String a, String b, int maxDist) {
        return damerauLevenshtein(a, b, b.length(), maxDist);
    }
}
