package com.custom.glassfp;

/**
 * Simple timestamp-based click debouncer for UI dialog/sheet openers.
 * Pure Java so it is unit-testable.
 */
public final class UiClickGuard {
    public static final long DEFAULT_DEBOUNCE_MS = 350L;

    private final long debounceMs;
    private long lastAcceptedMs = -1L;

    public UiClickGuard() {
        this(DEFAULT_DEBOUNCE_MS);
    }

    public UiClickGuard(long debounceMs) {
        this.debounceMs = Math.max(0L, debounceMs);
    }

    /**
     * Returns true if the click at {@code nowMs} should proceed, or false if it falls inside
     * the debounce window since the last accepted click.
     */
    public boolean allow(long nowMs) {
        if (lastAcceptedMs >= 0L && nowMs >= lastAcceptedMs && (nowMs - lastAcceptedMs) < debounceMs) {
            return false;
        }
        lastAcceptedMs = nowMs;
        return true;
    }

    public void reset() {
        lastAcceptedMs = -1L;
    }

    public long debounceMs() {
        return debounceMs;
    }
}
