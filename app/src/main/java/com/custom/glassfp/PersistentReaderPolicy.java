package com.custom.glassfp;

/**
 * Lifecycle rules for the root readers (raw touch cat, UDFPS logcat), v3.3.
 *
 * The readers are started once per service lifetime and are never stopped on unlock,
 * screen-off or screen-on. Stopping and restarting them spawned new su sessions, and each
 * Magisk su session starts helper processes that cost CPU right around the lockscreen.
 * While unlocked, events are dropped inside the reader thread.
 */
public final class PersistentReaderPolicy {
    private PersistentReaderPolicy() {}

    public static final long BACKOFF_BASE_MS = 1_500L;
    public static final long BACKOFF_MAX_MS = 30_000L;

    /** Readers are stopped only when the accessibility service itself goes away. */
    public static boolean shouldStopReaders(boolean serviceGone) {
        return serviceGone;
    }

    /** Raw touch is delivered only while the keyguard is locked (screen on or off). */
    public static boolean acceptRawTouch(boolean locked) {
        return locked;
    }

    /** UDFPS logs are delivered while locked, or while a late auth result is still expected. */
    public static boolean acceptUdfps(boolean locked, boolean awaitingLateAuth) {
        return locked || awaitingLateAuth;
    }

    public static long restartBackoffMs(int failures) {
        int n = Math.max(1, Math.min(failures, 20));
        long ms = BACKOFF_BASE_MS * n;
        return Math.min(BACKOFF_MAX_MS, ms);
    }
}
