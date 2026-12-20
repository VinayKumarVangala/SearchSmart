package com.searchsmart.metrics;

import com.searchsmart.config.SearchSmartProperties;
import com.searchsmart.data.SearchDataStore;
import com.searchsmart.dto.MetricsSnapshot;
import com.searchsmart.dto.SearchMetrics;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MetricsCollectorTest {

    @Test
    void isolatesPerSessionMetricsAndSuppressesInternalRecording() {
        SearchDataStore dataStore = new SearchDataStore(new SearchSmartProperties());
        MetricsCollector collector = new MetricsCollector(dataStore);

        SearchMetrics linearSample = new SearchMetrics(1_200_000L, 1_100_000L, 0L, 10, 5, 100_000, 0, false, false, 0, false);
        SearchMetrics smartSample = new SearchMetrics(20_000L, 3_400L, 16_600L, 10, 5, 0, 4, false, false, 0, false);

        // Record into session A
        collector.recordLinear("session-a", linearSample);
        collector.recordSmart("session-a", smartSample);

        // Internal warmup/benchmark suppression must never affect global or session counters
        MetricsCollector.runWithoutRecording(() -> {
            collector.recordLinear("session-a", linearSample);
            collector.recordSmart("session-a", smartSample);
            collector.recordLinear("session-b", linearSample);
        });

        // Session B must start cleanly at 0 and resetting Session B must never wipe Session A
        MetricsSnapshot snapB = collector.snapshot("session-b", 0, 1000, List.of(), List.of());
        assertThat(snapB.linear().totalRequests()).isZero();
        assertThat(snapB.smart().totalRequests()).isZero();

        collector.recordSmart("session-b", smartSample);
        collector.reset("session-b");

        MetricsSnapshot snapAAfterBReset = collector.snapshot("session-a", 0, 1000, List.of(), List.of());
        assertThat(snapAAfterBReset.linear().totalRequests()).isEqualTo(1);
        assertThat(snapAAfterBReset.smart().totalRequests()).isEqualTo(1);

        MetricsSnapshot snapBAfterReset = collector.snapshot("session-b", 0, 1000, List.of(), List.of());
        assertThat(snapBAfterReset.smart().totalRequests()).isZero();
    }
}
