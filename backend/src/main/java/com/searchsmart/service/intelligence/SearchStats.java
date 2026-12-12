package com.searchsmart.service.intelligence;

import java.time.Duration;
import java.time.Instant;
import java.util.PriorityQueue;

/**
 * Shared thread-safe activity record for one canonical SearchTerm ID.
 * Powers BOTH lifetime popularity and recent-window trending from a single map entry,
 * avoiding duplicate global statistics maps.
 */
public final class SearchStats {

    private static final int MAX_RECENT_EVENTS = 256;

    private long lifetimeSearchCount;
    private long selectionCount;
    private Instant lastSearchedAt;
    private final PriorityQueue<Instant> recentTimestamps = new PriorityQueue<>();

    public synchronized void recordSearch(Instant now) {
        lifetimeSearchCount++;
        appendRecent(now);
    }

    public synchronized void recordSelection(Instant now) {
        lifetimeSearchCount++;
        selectionCount++;
        appendRecent(now);
    }

    public synchronized void seedSynthetic(long lifetimeCount, long selections, int recentCount, Instant now) {
        this.lifetimeSearchCount += lifetimeCount;
        this.selectionCount += selections;
        this.lastSearchedAt = now;
        int capped = Math.min(recentCount, MAX_RECENT_EVENTS);
        for (int i = 0; i < capped; i++) {
            appendRecent(now.minusSeconds((long) i * 30L));
        }
    }

    public synchronized long getLifetimeSearchCount() {
        return lifetimeSearchCount;
    }

    public synchronized long getSelectionCount() {
        return selectionCount;
    }

    public synchronized Instant getLastSearchedAt() {
        return lastSearchedAt;
    }

    /**
     * Computes true time-windowed recent activity count by pruning expired events.
     */
    public synchronized long getRecentWindowCount(Instant now, Duration window) {
        Instant cutoff = now.minus(window);
        while (!recentTimestamps.isEmpty() && recentTimestamps.peek().isBefore(cutoff)) {
            recentTimestamps.poll();
        }
        return recentTimestamps.size();
    }

    private void appendRecent(Instant timestamp) {
        if (lastSearchedAt == null || timestamp.isAfter(lastSearchedAt)) {
            lastSearchedAt = timestamp;
        }
        recentTimestamps.add(timestamp);
        if (recentTimestamps.size() > MAX_RECENT_EVENTS) {
            recentTimestamps.poll();
        }
    }
}
