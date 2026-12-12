package com.searchsmart.service.intelligence;

import com.searchsmart.config.SearchSmartProperties;
import com.searchsmart.dto.SearchResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Thread-safe bounded LRU prefix-result cache backed by an access-order LinkedHashMap.
 *
 * Personalised isolation invariant:
 * CacheKey strictly includes (normalizedQuery, limit, userId, profileVersion).
 * - User A's personalised results can never leak to User B.
 * - Any user selection increments profileVersion, automatically bypassing stale entries.
 */
@Service
public class LruSearchCache {

    public record CacheKey(
            String normalizedQuery,
            int limit,
            String userId,
            long profileVersion
    ) {
    }

    private record CacheEntry(
            SearchResponse response,
            Instant expiresAt
    ) {
    }

    private final int maxEntries;
    private final long ttlSeconds;
    private final Map<CacheKey, CacheEntry> cache;
    private volatile Clock clock = Clock.systemUTC();

    @Autowired
    public LruSearchCache(SearchSmartProperties properties) {
        this(properties.getCache().getMaxEntries(), properties.getCache().getTtlSeconds());
    }

    public LruSearchCache(int maxEntries, long ttlSeconds) {
        this.maxEntries = Math.max(1, maxEntries);
        this.ttlSeconds = Math.max(1L, ttlSeconds);
        this.cache = new LinkedHashMap<>(Math.min(this.maxEntries, 256), 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<CacheKey, CacheEntry> eldest) {
                return size() > LruSearchCache.this.maxEntries;
            }
        };
    }

    public void setClock(Clock clock) {
        this.clock = clock;
    }

    public synchronized Optional<SearchResponse> get(CacheKey key) {
        CacheEntry entry = cache.get(key);
        if (entry == null) {
            return Optional.empty();
        }
        if (clock.instant().isAfter(entry.expiresAt())) {
            cache.remove(key);
            return Optional.empty();
        }
        return Optional.of(entry.response());
    }

    public synchronized void put(CacheKey key, SearchResponse response) {
        Instant expiresAt = clock.instant().plusSeconds(ttlSeconds);
        cache.put(key, new CacheEntry(response, expiresAt));
    }

    public synchronized void clear() {
        cache.clear();
    }

    public synchronized int size() {
        return cache.size();
    }

    public int maxEntries() {
        return maxEntries;
    }
}
