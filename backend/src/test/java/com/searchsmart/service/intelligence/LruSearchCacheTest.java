package com.searchsmart.service.intelligence;

import com.searchsmart.dto.SearchMetrics;
import com.searchsmart.dto.SearchResponse;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class LruSearchCacheTest {

    @Test
    void enforcesLruEvictionTtlUserIsolationAndProfileVersionInvalidation() {
        LruSearchCache cache = new LruSearchCache(2, 60);
        Instant t0 = Instant.parse("2026-12-12T12:00:00Z");
        cache.setClock(Clock.fixed(t0, ZoneOffset.UTC));

        var keyAliceV1 = new LruSearchCache.CacheKey("laptop", 5, "alice", 1L);
        var keyBobV1 = new LruSearchCache.CacheKey("laptop", 5, "bob", 1L);
        var keyAliceV2 = new LruSearchCache.CacheKey("laptop", 5, "alice", 2L);
        var keyThird = new LruSearchCache.CacheKey("phone", 5, "charlie", 1L);

        SearchResponse aliceResp = stubResponse("alice");
        SearchResponse bobResp = stubResponse("bob");

        cache.put(keyAliceV1, aliceResp);
        cache.put(keyBobV1, bobResp);

        // User isolation + profileVersion invalidation
        assertThat(cache.get(keyAliceV1)).isPresent().get().extracting(SearchResponse::userId).isEqualTo("alice");
        assertThat(cache.get(keyBobV1)).isPresent().get().extracting(SearchResponse::userId).isEqualTo("bob");
        assertThat(cache.get(keyAliceV2)).isEmpty();

        // Touch Alice so Bob becomes least recently used, then insert third entry -> Bob evicted
        cache.get(keyAliceV1);
        cache.put(keyThird, stubResponse("charlie"));
        assertThat(cache.size()).isEqualTo(2);
        assertThat(cache.get(keyAliceV1)).isPresent();
        assertThat(cache.get(keyBobV1)).isEmpty();

        // Advance past TTL -> Alice expires
        cache.setClock(Clock.fixed(t0.plusSeconds(61), ZoneOffset.UTC));
        assertThat(cache.get(keyAliceV1)).isEmpty();
    }

    private static SearchResponse stubResponse(String userId) {
        return new SearchResponse(
                "SMART", "laptop", "laptop", userId,
                List.of(), List.of(), List.of(), List.of(), List.of(),
                null,
                new SearchMetrics(100, 50, 50, 0, 0, 0, 0, false, false, 0, false),
                "stub"
        );
    }
}
