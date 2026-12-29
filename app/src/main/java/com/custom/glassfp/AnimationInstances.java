package com.custom.glassfp;

/**
 * Pure helper for overlapping animation instances: every accepted trigger starts a new instance
 * immediately, at most {@link #MAX_INSTANCES} run at once (the oldest is dropped), and one physical
 * touch cannot start two instances inside the debounce window.
 */
public final class AnimationInstances {
    public static final int MAX_INSTANCES = 2;
    public static final long DEBOUNCE_MS = 120L;

    private final long[] starts = new long[MAX_INSTANCES];
    private int count = 0;
    private long lastAcceptedMs = -1L;
    private int dropped = 0;

    /** Returns true if a new instance was started. */
    public boolean trigger(long now) {
        if (lastAcceptedMs >= 0L && now >= lastAcceptedMs && now - lastAcceptedMs < DEBOUNCE_MS) {
            return false;
        }
        lastAcceptedMs = now;
        if (count == MAX_INSTANCES) {
            System.arraycopy(starts, 1, starts, 0, MAX_INSTANCES - 1);
            count--;
            dropped++;
        }
        starts[count++] = now;
        return true;
    }

    /** Removes the instance with the given start time (finished). */
    public void finish(long startMs) {
        for (int i = 0; i < count; i++) {
            if (starts[i] == startMs) {
                System.arraycopy(starts, i + 1, starts, i, count - i - 1);
                count--;
                return;
            }
        }
    }

    public void clear() {
        count = 0;
    }

    public int count() { return count; }
    public long startAt(int i) { return starts[i]; }
    public int droppedCount() { return dropped; }
    public long lastAcceptedMs() { return lastAcceptedMs; }
}
