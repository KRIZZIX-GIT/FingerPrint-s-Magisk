package com.custom.glassfp;

/**
 * Pure lifecycle rules for the pre-warmed standby animation overlay.
 *
 * Keeping the INVISIBLE overlay attached across screen-off while locked avoids WindowManager
 * addView() + shader compilation races when the user wakes the screen and immediately touches
 * the fingerprint sensor. The overlay is torn down once unlocked (after any running unlock
 * animation finishes).
 */
public final class StandbyOverlayPolicy {
    private StandbyOverlayPolicy() {}

    /** On screen-off: keep standby overlay attached (INVISIBLE) while locked; destroy if unlocked. */
    public static boolean shouldKeepStandbyOnScreenOff(boolean locked) {
        return locked;
    }

    /** When an animation finishes: keep standby while locked; destroy once unlocked. */
    public static boolean shouldDestroyOnAnimationDone(boolean locked) {
        return !locked;
    }

    /** On unlock transition: destroy immediately only if no unlock animation is running. */
    public static boolean shouldDestroyOnUnlock(boolean animationRunning) {
        return !animationRunning;
    }

    /** Whether standby overlay may be pre-attached right now (allowed while locked, even screen-off). */
    public static boolean canPrepareStandby(boolean connected, boolean locked, boolean blockedByNonFp) {
        return connected && locked && !blockedByNonFp;
    }
}
