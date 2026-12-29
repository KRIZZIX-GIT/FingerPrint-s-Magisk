package com.custom.glassfp;

/**
 * Pure state machine for the custom lockscreen fingerprint icon.
 *
 * Rules:
 *  - finger down on the scanner hides the icon (never block the optical HBM illumination);
 *  - finger up / failed auth while still locked schedules a quick restore (RESTORE_DELAY_MS);
 *  - if no release event ever arrives, a short fallback restores it (fallbackMs, <= 600 ms);
 *  - successful auth or keyguard going away keeps it hidden until the keyguard is locked again;
 *  - while the PIN/password/pattern bouncer is shown the icon stays hidden.
 */
public final class IconVisibilityController {
    public static final long RESTORE_DELAY_MS = 180L;
    public static final long NONROOT_FALLBACK_MS = 500L;
    public static final long MAGISK_FALLBACK_MS = 600L;

    private final long fallbackMs;
    private boolean fingerDown = false;
    private boolean suppressed = false;
    private boolean successHidden = false;
    private boolean bouncer = false;
    private boolean locked = true;
    private long hiddenAt = 0L;
    private long restoreAt = -1L;

    public IconVisibilityController(long fallbackMs) {
        this.fallbackMs = Math.max(RESTORE_DELAY_MS, Math.min(600L, fallbackMs));
    }

    public void onFingerDown(long now) {
        fingerDown = true;
        if (successHidden && locked) {
            // A new touch after a success that never unlocked (e.g. dismissed) starts fresh.
            successHidden = false;
        }
        suppressed = true;
        hiddenAt = now;
        restoreAt = -1L;
    }

    public void onFingerUp(long now) {
        fingerDown = false;
        if (suppressed && !successHidden) restoreAt = now + RESTORE_DELAY_MS;
    }

    public void onAuthFailed(long now) {
        fingerDown = false;
        successHidden = false;
        suppressed = true;
        restoreAt = now + RESTORE_DELAY_MS;
    }

    public void onAuthSucceeded(long now) {
        successHidden = true;
        suppressed = true;
        hiddenAt = now;
        restoreAt = -1L;
    }

    public void onKeyguardLocked(boolean isLocked, long now) {
        if (isLocked && !locked) {
            // Back on the lockscreen: show the icon again.
            successHidden = false;
            suppressed = false;
            fingerDown = false;
            bouncer = false;
            restoreAt = -1L;
        }
        if (!isLocked) {
            successHidden = true;
            suppressed = true;
            restoreAt = -1L;
        }
        locked = isLocked;
    }

    public void onBouncerShown(boolean shown, long now) {
        bouncer = shown;
        if (!shown && locked && !successHidden && !fingerDown && suppressed) {
            restoreAt = now + RESTORE_DELAY_MS;
        }
    }

    /** Advances timers; returns true if the icon should be visible now. */
    public boolean isVisible(long now) {
        if (!locked || bouncer || successHidden) return false;
        if (!suppressed) return true;
        if (restoreAt >= 0L && now >= restoreAt && !fingerDown) {
            suppressed = false;
            restoreAt = -1L;
            return true;
        }
        if (now - hiddenAt >= fallbackMs) {
            // Safety fallback: no release/result event arrived.
            suppressed = false;
            fingerDown = false;
            restoreAt = -1L;
            return true;
        }
        return false;
    }

    /** Milliseconds until the next timer could change visibility, or -1 if none pending. */
    public long nextCheckDelay(long now) {
        if (!suppressed || !locked || successHidden) return -1L;
        long fallback = hiddenAt + fallbackMs - now;
        long restore = restoreAt >= 0L && !fingerDown ? restoreAt - now : Long.MAX_VALUE;
        long d = Math.min(fallback, restore);
        return Math.max(0L, d);
    }

    /** Screen turned off while locked: prepare the icon to be visible for the next wake. */
    public void onScreenOffWhileLocked(long now) {
        if (!locked || bouncer) return;
        successHidden = false;
        suppressed = false;
        fingerDown = false;
        restoreAt = -1L;
    }

    public boolean isSuppressed() { return suppressed; }
    public boolean isBouncerShown() { return bouncer; }
    public boolean isFingerDown() { return fingerDown; }
}
