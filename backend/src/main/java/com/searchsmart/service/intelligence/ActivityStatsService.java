package com.searchsmart.service.intelligence;

import com.searchsmart.config.SearchSmartProperties;
import com.searchsmart.data.SearchDataStore;
import com.searchsmart.model.SearchTerm;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Single shared activity-statistics store keyed by canonical SearchTerm ID.
 * Reuses one ConcurrentHashMap<Integer, SearchStats> to compute BOTH:
 * - Lifetime popularity (from lifetimeSearchCount + selectionCount)
 * - Recent-window trending (from timestamped recent-window events)
 *
 * No duplicated popularity/trending maps exist anywhere in the application.
 */
@Service
public class ActivityStatsService {

    private final SearchDataStore dataStore;
    private final SearchSmartProperties properties;
    private final ConcurrentHashMap<Integer, SearchStats> statsByTermId = new ConcurrentHashMap<>();
    private volatile Clock clock = Clock.systemUTC();

    public ActivityStatsService(SearchDataStore dataStore, SearchSmartProperties properties) {
        this.dataStore = dataStore;
        this.properties = properties;
    }

    @PostConstruct
    public void seedSyntheticBaselineActivity() {
        List<SearchTerm> dictionary = dataStore.getDictionary();
        if (dictionary.isEmpty()) {
            return;
        }
        Random random = new Random(properties.getDataset().getSeed() + 99L);
        Instant now = clock.instant();

        // Deterministically seed a subset of showcase and catalog terms with clearly synthetic activity
        for (int i = 0; i < dictionary.size(); i++) {
            SearchTerm term = dictionary.get(i);
            String norm = term.normalizedText();
            boolean isShowcase = norm.equals("wireless headphones")
                    || norm.equals("wireless headphones noise cancelling")
                    || norm.equals("best laptop under 80k")
                    || norm.equals("best laptop for coding")
                    || norm.equals("gaming laptop rtx 4060")
                    || norm.equals("skin care sunscreen spf 50")
                    || norm.equals("vitamin c face serum")
                    || norm.equals("hair serum frizz control")
                    || norm.equals("apple macbook")
                    || norm.equals("sony wh-1000xm5");

            if (isShowcase) {
                long lifetime = 180 + random.nextInt(320);
                long selections = 45 + random.nextInt(120);
                int recent = 12 + random.nextInt(30);
                statsByTermId.computeIfAbsent(term.id(), k -> new SearchStats())
                        .seedSynthetic(lifetime, selections, recent, now);
            } else if (i % 15 == 0) {
                long lifetime = 5 + random.nextInt(95);
                long selections = random.nextInt(25);
                int recent = random.nextInt(8);
                statsByTermId.computeIfAbsent(term.id(), k -> new SearchStats())
                        .seedSynthetic(lifetime, selections, recent, now);
            }
        }
    }

    /**
     * Allows deterministic time-window tests to control the clock.
     */
    public void setClock(Clock clock) {
        this.clock = clock;
    }

    public void recordSearchHit(int termId) {
        if (termId <= 0) {
            return;
        }
        statsByTermId.computeIfAbsent(termId, k -> new SearchStats()).recordSearch(clock.instant());
    }

    public void recordSelection(int termId) {
        if (termId <= 0) {
            return;
        }
        statsByTermId.computeIfAbsent(termId, k -> new SearchStats()).recordSelection(clock.instant());
    }

    public SearchStats getStats(int termId) {
        return statsByTermId.get(termId);
    }

    /**
     * Normalized lifetime popularity score in [0.0, 1.0].
     */
    public double getNormalizedPopularity(int termId) {
        SearchStats stats = statsByTermId.get(termId);
        if (stats == null) {
            return 0.0;
        }
        double weighted = stats.getLifetimeSearchCount() + (stats.getSelectionCount() * 2.5);
        return Math.min(1.0, Math.log1p(weighted) / Math.log1p(800.0));
    }

    /**
     * Normalized recent-window trending score in [0.0, 1.0], strictly separated from lifetime popularity.
     */
    public double getNormalizedTrending(int termId) {
        SearchStats stats = statsByTermId.get(termId);
        if (stats == null) {
            return 0.0;
        }
        Duration window = Duration.ofMinutes(Math.max(1, properties.getTrending().getRecentWindowMinutes()));
        long recentCount = stats.getRecentWindowCount(clock.instant(), window);
        return Math.min(1.0, Math.log1p(recentCount) / Math.log1p(60.0));
    }

    public List<String> getTopPopularTerms(int limit) {
        return statsByTermId.entrySet().stream()
                .sorted(Comparator.<Map.Entry<Integer, SearchStats>>comparingLong(
                        e -> e.getValue().getLifetimeSearchCount() + e.getValue().getSelectionCount() * 2L
                ).reversed())
                .limit(limit)
                .map(e -> dataStore.getTerm(e.getKey()))
                .filter(t -> t != null)
                .map(SearchTerm::text)
                .toList();
    }

    public List<String> getTopTrendingTerms(int limit) {
        Instant now = clock.instant();
        Duration window = Duration.ofMinutes(Math.max(1, properties.getTrending().getRecentWindowMinutes()));
        return statsByTermId.entrySet().stream()
                .map(e -> Map.entry(e.getKey(), e.getValue().getRecentWindowCount(now, window)))
                .filter(e -> e.getValue() > 0)
                .sorted(Comparator.<Map.Entry<Integer, Long>>comparingLong(Map.Entry::getValue).reversed())
                .limit(limit)
                .map(e -> dataStore.getTerm(e.getKey()))
                .filter(t -> t != null)
                .map(SearchTerm::text)
                .toList();
    }
}
