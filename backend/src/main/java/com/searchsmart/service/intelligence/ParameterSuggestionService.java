package com.searchsmart.service.intelligence;

import com.searchsmart.data.SearchDataStore;
import com.searchsmart.dto.ParameterSuggestion;
import com.searchsmart.model.Product;
import com.searchsmart.model.SearchIntent;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Advanced extension: Intent-aware dynamic budget/parameter autocomplete.
 *
 * Guarantees:
 * 1. Strictly separates numeric-prefix completions (e.g. "8" -> 80k, 85k, 88k)
 *    from flexible alternatives (e.g. 75k, 90k).
 * 2. Ranks candidate values using selection frequency (stronger than typed evidence),
 *    recency, and contextual category relevance.
 * 3. Verifies actual catalogue inventory in SearchDataStore before setting inventoryConfirmed.
 */
@Service
public class ParameterSuggestionService {

    public record ParameterCompletionResult(
            List<ParameterSuggestion> strictPrefixCompletions,
            List<ParameterSuggestion> flexibleAlternatives
    ) {
    }

    private static final Map<String, int[]> CATEGORY_BUDGET_TIERS_INR = Map.of(
            "Laptops", new int[]{40000, 50000, 60000, 65000, 70000, 75000, 80000, 85000, 88000, 90000, 100000, 120000, 150000, 180000},
            "Smartphones", new int[]{15000, 20000, 25000, 30000, 35000, 40000, 50000, 60000, 75000, 80000, 85000, 100000, 120000, 140000},
            "Audio", new int[]{1500, 2000, 3000, 5000, 8000, 8500, 10000, 15000, 20000, 25000, 30000, 35000},
            "Hair Care", new int[]{300, 500, 800, 850, 1000, 1500, 2000, 3000, 4000},
            "Skin Care", new int[]{300, 500, 800, 850, 1000, 1500, 2000, 3000, 3500},
            "Home Appliances", new int[]{2000, 5000, 8000, 10000, 15000, 20000, 30000, 40000, 50000, 60000},
            "Wearables", new int[]{2000, 3000, 5000, 8000, 10000, 15000, 25000, 30000, 50000, 60000},
            "Accessories", new int[]{800, 1000, 2000, 3000, 5000, 8000, 10000, 15000, 18000}
    );

    private final SearchDataStore dataStore;
    private volatile Clock clock = Clock.systemUTC();

    public ParameterSuggestionService(SearchDataStore dataStore) {
        this.dataStore = dataStore;
    }

    public void setClock(Clock clock) {
        this.clock = clock;
    }

    public ParameterCompletionResult suggest(SearchIntent intent, UserProfile profile) {
        if (intent == null || intent.numericPrefix() == null || intent.numericPrefix().isBlank()) {
            return new ParameterCompletionResult(List.of(), List.of());
        }

        int[] tiers = CATEGORY_BUDGET_TIERS_INR.getOrDefault(
                intent.category(),
                new int[]{1000, 5000, 10000, 25000, 50000, 80000, 100000}
        );
        List<Product> categoryProducts = dataStore.getProductsByCategory(intent.category());
        String numericPrefix = intent.numericPrefix();
        Instant now = clock.instant();

        List<ParameterSuggestion> strictMatches = new ArrayList<>();
        List<ParameterSuggestion> flexibleMatches = new ArrayList<>();

        for (int tierInr : tiers) {
            String displayCompact = formatCompact(tierInr);
            String rawNumber = String.valueOf(tierInr);
            boolean isStrictPrefix = displayCompact.startsWith(numericPrefix) || rawNumber.startsWith(numericPrefix);

            int matchingProducts = countInventory(categoryProducts, tierInr, intent.operator());
            boolean inventoryConfirmed = matchingProducts > 0;

            double score = computeParameterScore(tierInr, intent.category(), profile, inventoryConfirmed, isStrictPrefix, now);
            String completedQuery = intent.rawPhrase() + " " + displayCompact;

            String reason = buildReason(profile, intent.category(), tierInr, isStrictPrefix, matchingProducts);

            ParameterSuggestion suggestion = new ParameterSuggestion(
                    completedQuery,
                    "₹" + String.format("%,d", tierInr) + " (" + displayCompact + ")",
                    tierInr,
                    tierInr >= 1000 ? "K" : "INR",
                    isStrictPrefix,
                    Math.round(score * 1000.0) / 1000.0,
                    matchingProducts,
                    inventoryConfirmed,
                    reason
            );

            if (isStrictPrefix) {
                strictMatches.add(suggestion);
            } else if (isNearbyFlexibleCandidate(numericPrefix, tierInr, tiers)) {
                flexibleMatches.add(suggestion);
            }
        }

        strictMatches.sort(Comparator.comparingDouble(ParameterSuggestion::score).reversed()
                .thenComparingInt(ParameterSuggestion::numericValueInr));
        flexibleMatches.sort(Comparator.comparingDouble(ParameterSuggestion::score).reversed()
                .thenComparingInt(ParameterSuggestion::numericValueInr));

        return new ParameterCompletionResult(
                strictMatches.stream().limit(4).toList(),
                flexibleMatches.stream().limit(3).toList()
        );
    }

    private double computeParameterScore(
            int tierInr,
            String category,
            UserProfile profile,
            boolean inventoryConfirmed,
            boolean strictPrefix,
            Instant now
    ) {
        double selectionRecencyComponent = 0.0;
        if (profile != null) {
            ParameterPreference pref = profile.getParameterPreference(category, tierInr);
            if (pref != null) {
                double evidence = pref.weightedEvidence(); // selection=3.0, typed=0.5
                double normalizedEvidence = Math.min(1.0, evidence / 6.0);
                double recencyFactor = 1.0;
                if (pref.getLastUsedAt() != null) {
                    long hoursAgo = Math.max(0, Duration.between(pref.getLastUsedAt(), now).toHours());
                    recencyFactor = 1.0 / (1.0 + (hoursAgo * 0.1));
                }
                selectionRecencyComponent = normalizedEvidence * (0.7 + 0.3 * recencyFactor);
            }
        }
        double contextualRelevance = inventoryConfirmed ? 0.35 : 0.05;
        double prefixPrecision = strictPrefix ? 0.25 : 0.10;
        return Math.min(1.0, (0.50 * selectionRecencyComponent) + contextualRelevance + prefixPrecision);
    }

    private static int countInventory(List<Product> products, int budgetInr, String operator) {
        int count = 0;
        for (Product p : products) {
            if ("AROUND".equals(operator)) {
                if (Math.abs(p.priceInr() - budgetInr) <= budgetInr * 0.15) {
                    count++;
                }
            } else {
                if (p.priceInr() <= budgetInr) {
                    count++;
                }
            }
        }
        return count;
    }

    private static boolean isNearbyFlexibleCandidate(String numericPrefix, int candidateTierInr, int[] tiers) {
        try {
            int parsed = Integer.parseInt(numericPrefix);
            int estimatedScale = tiers[tiers.length / 2] >= 20000 ? 10000 : 1000;
            int target = parsed < 10 ? parsed * estimatedScale
                    : (parsed < 500 ? parsed * 1000 : parsed);
            double diffRatio = Math.abs(candidateTierInr - target) / (double) Math.max(1, target);
            return diffRatio <= 0.25;
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    private static String buildReason(
            UserProfile profile,
            String category,
            int tierInr,
            boolean strictPrefix,
            int matchingProducts
    ) {
        StringBuilder sb = new StringBuilder();
        sb.append(strictPrefix ? "Strict numeric prefix match" : "Flexible budget alternative");
        if (profile != null) {
            ParameterPreference pref = profile.getParameterPreference(category, tierInr);
            if (pref != null && pref.getSelectionCount() > 0) {
                sb.append(" • Selected ").append(pref.getSelectionCount()).append("x by user");
            } else if (pref != null && pref.getTypedCount() > 0) {
                sb.append(" • Typed ").append(pref.getTypedCount()).append("x (lower weight than selection)");
            }
        }
        if (matchingProducts > 0) {
            sb.append(" • ").append(matchingProducts).append(" catalogue items confirmed");
        } else {
            sb.append(" • No catalogue items at this budget");
        }
        return sb.toString();
    }

    public static String formatCompact(int valueInr) {
        if (valueInr >= 1000 && valueInr % 1000 == 0) {
            return (valueInr / 1000) + "k";
        }
        return String.valueOf(valueInr);
    }
}
