package com.searchsmart.metrics;

import com.searchsmart.data.SearchDataStore;
import com.searchsmart.dto.EngineMetricSummary;
import com.searchsmart.dto.MetricsSnapshot;
import com.searchsmart.dto.SearchMetrics;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;

/**
 * Thread-safe shared metrics collector tracking live per-engine latency,
 * retrieval vs end-to-end separation, throughput, work counters, and cache stats.
 *
 * Uses a bounded ring buffer per engine for exact median and P95 calculations
 * without unbounded memory growth.
 */
@Component
public class MetricsCollector {

    private static final int LATENCY_WINDOW_SIZE = 2048;

    private final SearchDataStore dataStore;
    private final EngineAccumulator linearStats = new EngineAccumulator("LINEAR");
    private final EngineAccumulator smartStats = new EngineAccumulator("SMART");
    private volatile Instant sinceResetAt = Instant.now();

    public MetricsCollector(SearchDataStore dataStore) {
        this.dataStore = dataStore;
    }

    public void recordLinear(SearchMetrics metrics) {
        linearStats.record(metrics);
    }

    public void recordSmart(SearchMetrics metrics) {
        smartStats.record(metrics);
    }

    public MetricsSnapshot snapshot(
            int cacheCurrentSize,
            int cacheMaxSize,
            List<String> topTrendingTerms,
            List<String> topPopularTerms
    ) {
        Instant now = Instant.now();
        double elapsedSeconds = Math.max(0.001, Duration.between(sinceResetAt, now).toNanos() / 1_000_000_000.0);
        return new MetricsSnapshot(
                now,
                sinceResetAt,
                dataStore.getCatalogSummary(),
                linearStats.toSummary(elapsedSeconds),
                smartStats.toSummary(elapsedSeconds),
                cacheCurrentSize,
                cacheMaxSize,
                topTrendingTerms,
                topPopularTerms,
                true
        );
    }

    public synchronized void reset() {
        linearStats.reset();
        smartStats.reset();
        sinceResetAt = Instant.now();
    }

    private static final class EngineAccumulator {
        private final String engine;
        private final long[] latencyRing = new long[LATENCY_WINDOW_SIZE];
        private int ringCount = 0;
        private int ringIndex = 0;

        private long totalRequests = 0;
        private long lastLatencyNanos = 0;
        private long totalLatencyNanos = 0;
        private long totalRetrievalNanos = 0;
        private long totalTermsScanned = 0;
        private long totalTrieNodesVisited = 0;
        private long totalCandidateCount = 0;
        private long cacheHits = 0;
        private long cacheMisses = 0;
        private long totalCacheHitLatencyNanos = 0;
        private long totalCacheMissLatencyNanos = 0;
        private long incrementalHits = 0;
        private long typoFallbacks = 0;

        EngineAccumulator(String engine) {
            this.engine = engine;
        }

        synchronized void record(SearchMetrics m) {
            totalRequests++;
            lastLatencyNanos = m.latencyNanos();
            totalLatencyNanos += m.latencyNanos();
            totalRetrievalNanos += m.retrievalNanos();
            totalTermsScanned += m.termsScanned();
            totalTrieNodesVisited += m.trieNodesVisited();
            totalCandidateCount += m.candidateCount();

            latencyRing[ringIndex] = m.latencyNanos();
            ringIndex = (ringIndex + 1) % LATENCY_WINDOW_SIZE;
            if (ringCount < LATENCY_WINDOW_SIZE) {
                ringCount++;
            }

            if (m.cacheHit()) {
                cacheHits++;
                totalCacheHitLatencyNanos += m.latencyNanos();
            } else if ("SMART".equals(engine)) {
                cacheMisses++;
                totalCacheMissLatencyNanos += m.latencyNanos();
            }
            if (m.incrementalHit()) {
                incrementalHits++;
            }
            if (m.typoFallbackUsed()) {
                typoFallbacks++;
            }
        }

        synchronized void reset() {
            ringCount = 0;
            ringIndex = 0;
            totalRequests = 0;
            lastLatencyNanos = 0;
            totalLatencyNanos = 0;
            totalRetrievalNanos = 0;
            totalTermsScanned = 0;
            totalTrieNodesVisited = 0;
            totalCandidateCount = 0;
            cacheHits = 0;
            cacheMisses = 0;
            totalCacheHitLatencyNanos = 0;
            totalCacheMissLatencyNanos = 0;
            incrementalHits = 0;
            typoFallbacks = 0;
        }

        synchronized EngineMetricSummary toSummary(double elapsedSeconds) {
            if (totalRequests == 0) {
                return new EngineMetricSummary(
                        engine, 0, 0, 0.0, 0.0, 0.0, 0.0, 0.0,
                        0.0, 0.0, 0.0, 0, 0, 0.0, 0.0, 0.0, 0, 0
                );
            }
            long[] sorted = Arrays.copyOf(latencyRing, ringCount);
            Arrays.sort(sorted);
            double median = percentile(sorted, 0.50);
            double p95 = percentile(sorted, 0.95);
            long totalCacheLookups = cacheHits + cacheMisses;
            double hitRate = totalCacheLookups == 0 ? 0.0 : (double) cacheHits / totalCacheLookups;
            double avgHitLatency = cacheHits == 0 ? 0.0 : (double) totalCacheHitLatencyNanos / cacheHits;
            double avgMissLatency = cacheMisses == 0 ? 0.0 : (double) totalCacheMissLatencyNanos / cacheMisses;

            return new EngineMetricSummary(
                    engine,
                    totalRequests,
                    lastLatencyNanos,
                    (double) totalLatencyNanos / totalRequests,
                    median,
                    p95,
                    (double) totalRetrievalNanos / totalRequests,
                    totalRequests / elapsedSeconds,
                    (double) totalTermsScanned / totalRequests,
                    (double) totalTrieNodesVisited / totalRequests,
                    (double) totalCandidateCount / totalRequests,
                    cacheHits,
                    cacheMisses,
                    hitRate,
                    avgHitLatency,
                    avgMissLatency,
                    incrementalHits,
                    typoFallbacks
            );
        }

        private static double percentile(long[] sorted, double p) {
            if (sorted.length == 0) {
                return 0.0;
            }
            int idx = (int) Math.ceil(p * sorted.length) - 1;
            idx = Math.max(0, Math.min(idx, sorted.length - 1));
            return sorted[idx];
        }
    }
}
