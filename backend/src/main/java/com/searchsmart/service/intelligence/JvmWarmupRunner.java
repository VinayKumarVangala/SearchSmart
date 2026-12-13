package com.searchsmart.service.intelligence;

import com.searchsmart.dto.SearchRequest;
import com.searchsmart.engine.LinearSearchEngine;
import com.searchsmart.engine.SmartSearchEngine;
import com.searchsmart.metrics.MetricsCollector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Fair startup JVM/JIT warmup executed once when the application becomes ready.
 *
 * Warms BOTH LinearSearchEngine and SmartSearchEngine equally so HotSpot C2 compiles
 * hot paths before the first user keystroke (preventing misleading 10-20ms cold-JIT
 * spikes on request #1). Immediately clears LruSearchCache and resets MetricsCollector
 * afterward so live user traffic starts with a clean empty cache and zeroed counters.
 */
@Component
public class JvmWarmupRunner {

    private static final Logger log = LoggerFactory.getLogger(JvmWarmupRunner.class);

    private static final List<String> WARMUP_QUERIES = List.of(
            "wir", "wireless", "sony", "fridge", "conditioner", "hair oil",
            "skin", "best lap", "best laptop under 8", "shoes", "guitar", "wirelesz"
    );

    private final LinearSearchEngine linearSearchEngine;
    private final SmartSearchEngine smartSearchEngine;
    private final LruSearchCache lruSearchCache;
    private final MetricsCollector metricsCollector;

    public JvmWarmupRunner(
            LinearSearchEngine linearSearchEngine,
            SmartSearchEngine smartSearchEngine,
            LruSearchCache lruSearchCache,
            MetricsCollector metricsCollector
    ) {
        this.linearSearchEngine = linearSearchEngine;
        this.smartSearchEngine = smartSearchEngine;
        this.lruSearchCache = lruSearchCache;
        this.metricsCollector = metricsCollector;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void warmUpBothEnginesEqually() {
        long start = System.nanoTime();
        String[] warmupUsers = {"anonymous", "demo-laptop-pro", "demo-audio-lover"};
        for (int round = 0; round < 60; round++) {
            String user = warmupUsers[round % warmupUsers.length];
            String session = "warmup-sess-" + (round % 4);
            lruSearchCache.clear();
            for (String q : WARMUP_QUERIES) {
                linearSearchEngine.search(new SearchRequest(q, 6, user, null, false));
                smartSearchEngine.search(new SearchRequest(q, 6, user, session, true));
                // Exercise cache-hit branch on second call too
                smartSearchEngine.search(new SearchRequest(q, 6, user, session, true));
            }
        }
        // Reset cache and live metrics so user sees 100% genuine empty-cache traffic
        lruSearchCache.clear();
        metricsCollector.reset();
        long elapsedMs = (System.nanoTime() - start) / 1_000_000L;
        log.info("Fair JVM JIT warmup completed for both Linear and Smart engines in {} ms (cache cleared, metrics reset).", elapsedMs);
    }
}
