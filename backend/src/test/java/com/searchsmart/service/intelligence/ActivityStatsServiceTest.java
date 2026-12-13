package com.searchsmart.service.intelligence;

import com.searchsmart.config.SearchSmartProperties;
import com.searchsmart.data.SearchDataStore;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class ActivityStatsServiceTest {

    @Test
    void distinguishesLifetimePopularityFromRecentWindowTrendingUsingOneSharedMap() {
        SearchSmartProperties props = new SearchSmartProperties();
        props.getTrending().setRecentWindowMinutes(30);
        SearchDataStore dataStore = new SearchDataStore(props);
        dataStore.loadDataset(20260412L, 500, 16);

        ActivityStatsService stats = new ActivityStatsService(dataStore, props);
        Instant t0 = Instant.parse("2026-12-12T10:00:00Z");
        stats.setClock(Clock.fixed(t0, ZoneOffset.UTC));

        int oldPopularTermId = dataStore.getDictionary().get(0).id();
        int newlyTrendingTermId = dataStore.getDictionary().get(1).id();

        // Record heavy old activity 2 hours ago on term A
        for (int i = 0; i < 40; i++) {
            stats.recordSearchHit(oldPopularTermId);
        }

        // Advance clock by 2 hours (beyond 30-min trending window) and record fresh hits on term B
        Instant t1 = t0.plusSeconds(7200);
        stats.setClock(Clock.fixed(t1, ZoneOffset.UTC));
        for (int i = 0; i < 8; i++) {
            stats.recordSearchHit(newlyTrendingTermId);
        }

        // Term A still dominates lifetime popularity, while Term B dominates recent-window trending
        assertThat(stats.getNormalizedPopularity(oldPopularTermId))
                .isGreaterThan(stats.getNormalizedPopularity(newlyTrendingTermId));
        assertThat(stats.getNormalizedTrending(newlyTrendingTermId))
                .isGreaterThan(stats.getNormalizedTrending(oldPopularTermId));
        assertThat(stats.getNormalizedTrending(oldPopularTermId)).isZero();
    }
}
