package com.searchsmart.service.intelligence;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Thread-safe per-user preference profile with bounded recent-search Deque,
 * category/brand/product affinities, parameter preferences, and monotonic profileVersion
 * for safe personalised LRU cache invalidation.
 */
public final class UserProfile {

    public static final int MAX_RECENT_HISTORY = 20;

    private final String userId;
    private final boolean syntheticSeeded;
    private final Deque<Integer> recentTermIds = new ArrayDeque<>(MAX_RECENT_HISTORY);
    private final Map<String, Integer> categoryCounts = new HashMap<>();
    private final Map<String, Integer> brandCounts = new HashMap<>();
    private final Map<Integer, Integer> productCounts = new HashMap<>();
    private final Map<String, Map<Integer, ParameterPreference>> parameterPreferences = new HashMap<>();
    private final AtomicLong profileVersion = new AtomicLong(1L);

    public UserProfile(String userId, boolean syntheticSeeded) {
        this.userId = userId;
        this.syntheticSeeded = syntheticSeeded;
    }

    public String getUserId() {
        return userId;
    }

    public boolean isSyntheticSeeded() {
        return syntheticSeeded;
    }

    public long getProfileVersion() {
        return profileVersion.get();
    }

    public synchronized void recordProductSelection(int termId, int productId, String category, String brand) {
        if (termId > 0) {
            recentTermIds.remove(termId);
            if (recentTermIds.size() >= MAX_RECENT_HISTORY) {
                recentTermIds.pollLast();
            }
            recentTermIds.addFirst(termId);
        }
        if (productId > 0) {
            productCounts.merge(productId, 1, Integer::sum);
        }
        if (category != null && !category.isBlank()) {
            categoryCounts.merge(category, 1, Integer::sum);
        }
        if (brand != null && !brand.isBlank()) {
            brandCounts.merge(brand, 1, Integer::sum);
        }
        profileVersion.incrementAndGet();
    }

    public synchronized void recordParameterTyped(String category, int valueInr, Instant now) {
        if (category == null || valueInr <= 0) {
            return;
        }
        parameterPreferences
                .computeIfAbsent(category.toLowerCase(), k -> new HashMap<>())
                .computeIfAbsent(valueInr, k -> new ParameterPreference())
                .recordTyped(now);
        profileVersion.incrementAndGet();
    }

    public synchronized void recordParameterSelection(String category, int valueInr, Instant now) {
        if (category == null || valueInr <= 0) {
            return;
        }
        parameterPreferences
                .computeIfAbsent(category.toLowerCase(), k -> new HashMap<>())
                .computeIfAbsent(valueInr, k -> new ParameterPreference())
                .recordSelected(now);
        profileVersion.incrementAndGet();
    }

    public synchronized List<Integer> getRecentTermIdsSnapshot() {
        return List.copyOf(recentTermIds);
    }

    public synchronized Map<String, Integer> getCategoryCountsSnapshot() {
        return new LinkedHashMap<>(categoryCounts);
    }

    public synchronized Map<String, Integer> getBrandCountsSnapshot() {
        return new LinkedHashMap<>(brandCounts);
    }

    public synchronized Map<Integer, Integer> getProductCountsSnapshot() {
        return new HashMap<>(productCounts);
    }

    public synchronized int getCategoryCount(String category) {
        return category == null ? 0 : categoryCounts.getOrDefault(category, 0);
    }

    public synchronized int getBrandCount(String brand) {
        return brand == null ? 0 : brandCounts.getOrDefault(brand, 0);
    }

    public synchronized int getProductCount(int productId) {
        return productCounts.getOrDefault(productId, 0);
    }

    public synchronized ParameterPreference getParameterPreference(String category, int valueInr) {
        if (category == null) {
            return null;
        }
        Map<Integer, ParameterPreference> catMap = parameterPreferences.get(category.toLowerCase());
        return catMap == null ? null : catMap.get(valueInr);
    }

    public synchronized Map<String, Map<Integer, Integer>> getParameterSelectionCountsSnapshot() {
        Map<String, Map<Integer, Integer>> result = new LinkedHashMap<>();
        parameterPreferences.forEach((cat, valMap) -> {
            Map<Integer, Integer> counts = new LinkedHashMap<>();
            valMap.forEach((val, pref) -> {
                if (pref.getSelectionCount() > 0) {
                    counts.put(val, pref.getSelectionCount());
                }
            });
            if (!counts.isEmpty()) {
                result.put(cat, counts);
            }
        });
        return result;
    }

    public synchronized List<Integer> getPreferredProductIds() {
        return new ArrayList<>(productCounts.keySet());
    }
}
