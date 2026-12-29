package com.custom.glassfp;

/**
 * Pure decision helper: did the keyguard go away because of the fingerprint, or because of a
 * PIN / password / pattern entered on the bouncer?
 *
 * Magisk edition: only a biometric AUTH_SUCCEEDED shortly before (or right after) the keyguard
 * dismissal counts as a fingerprint unlock.
 * Non-root edition: there is no auth result, so a fingerprint unlock is assumed only when the
 * scanner was touched shortly before the dismissal and nothing afterwards indicated the bouncer
 * (bouncer shown, keypad input) or a failed attempt.
 * In both editions a bouncer / credential event after the last scanner touch marks the unlock as
 * a password unlock.
 */
public final class UnlockSourceTracker {
    public static final long MAGISK_SUCCESS_WINDOW_MS = 1_500L;
    public static final long NONROOT_TOUCH_WINDOW_MS = 1_200L;

    private long lastTouchMs = -1L;
    private long lastSuccessMs = -1L;
    private long lastFailureMs = -1L;
    private long passwordSignalMs = -1L;

    public void onScannerTouch(long now) {
        lastTouchMs = now;
    }

    public void onAuthSucceeded(long now) {
        lastSuccessMs = now;
    }

    public void onAuthFailed(long now) {
        lastFailureMs = now;
    }

    /** Bouncer (PIN/password/pattern) became visible. */
    public void onBouncerShown(long now) {
        passwordSignalMs = now;
    }

    /** Keypad / password field / pattern input event. */
    public void onCredentialInput(long now) {
        passwordSignalMs = now;
    }

    /** Forget everything (new lock session). */
    public void reset() {
        lastTouchMs = -1L;
        lastSuccessMs = -1L;
        lastFailureMs = -1L;
        passwordSignalMs = -1L;
    }

    private static boolean recent(long eventMs, long now, long window) {
        return eventMs >= 0L && now >= eventMs && now - eventMs <= window;
    }

    /** A password-related signal arrived at or after the latest scanner touch. */
    private boolean passwordAfterTouch() {
        if (passwordSignalMs < 0L) return false;
        return lastTouchMs < 0L || passwordSignalMs >= lastTouchMs;
    }

    public boolean isFingerprintUnlockMagisk(long now) {
        if (!recent(lastSuccessMs, now, MAGISK_SUCCESS_WINDOW_MS)) return false;
        if (passwordSignalMs >= 0L && passwordSignalMs > lastSuccessMs
            && (lastTouchMs < 0L || passwordSignalMs >= lastTouchMs)) {
            return false;
        }
        return true;
    }

    /** Late AUTH_SUCCEEDED that arrives shortly after the keyguard already disappeared. */
    public boolean acceptsLateSuccessMagisk(long unlockedAtMs, long now) {
        if (unlockedAtMs < 0L || now - unlockedAtMs > MAGISK_SUCCESS_WINDOW_MS) return false;
        // Password was entered after the last touch and no newer touch happened: not a fingerprint unlock.
        if (passwordSignalMs >= 0L && (lastTouchMs < 0L || passwordSignalMs >= lastTouchMs)
            && passwordSignalMs <= unlockedAtMs) {
            return false;
        }
        return true;
    }

    public boolean isFingerprintUnlockNonRoot(long now) {
        if (!recent(lastTouchMs, now, NONROOT_TOUCH_WINDOW_MS)) return false;
        if (passwordAfterTouch()) return false;
        if (lastFailureMs >= 0L && lastFailureMs >= lastTouchMs) return false;
        return true;
    }

    /** A bouncer / keypad signal arrived after the latest scanner touch (or without any touch). */
    public boolean isPasswordUnlockIndicated() {
        return passwordAfterTouch();
    }

    public long lastTouchMs() { return lastTouchMs; }
    public long lastSuccessMs() { return lastSuccessMs; }
}
