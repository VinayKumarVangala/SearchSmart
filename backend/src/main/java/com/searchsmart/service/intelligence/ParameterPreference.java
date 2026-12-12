package com.searchsmart.service.intelligence;

import java.time.Instant;

/**
 * Tracks a user's historical interaction with a specific numeric parameter value (e.g. laptop budget 80,000 INR).
 * Explicit selection is weighted significantly higher than merely typing a value.
 */
public final class ParameterPreference {

    private int selectionCount;
    private int typedCount;
    private Instant lastUsedAt;

    public synchronized void recordTyped(Instant now) {
        typedCount++;
        lastUsedAt = now;
    }

    public synchronized void recordSelected(Instant now) {
        selectionCount++;
        lastUsedAt = now;
    }

    public synchronized int getSelectionCount() {
        return selectionCount;
    }

    public synchronized int getTypedCount() {
        return typedCount;
    }

    public synchronized Instant getLastUsedAt() {
        return lastUsedAt;
    }

    /**
     * Evidence score where explicit selection (weight 3.0) strongly outweighs mere typing (weight 0.5).
     */
    public synchronized double weightedEvidence() {
        return (selectionCount * 3.0) + (typedCount * 0.5);
    }
}
