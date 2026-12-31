package com.custom.glassfp;

/**
 * Pure policy governing when lockscreen wallpaper extraction is allowed.
 *
 * Wallpaper extraction spawns root processes and decodes/crops a full-screen bitmap, so it must
 * NEVER run on screen-on, on touch/trigger, or during/immediately after an animation.
 */
public final class WallpaperRefreshPolicy {
    /** Minimum idle quiet time after an animation finishes before background extraction may run. */
    public static final long IDLE_DEFER_MS = 1_500L;

    private WallpaperRefreshPolicy() {}

    public static boolean shouldExtractOnScreenOn() {
        return false;
    }

    public static boolean shouldExtractOnTrigger() {
        return false;
    }

    /**
     * Returns true only when the service is idle: no animation is running, the user is not
     * actively on the awake lockscreen about to touch the scanner, and at least
     * {@link #IDLE_DEFER_MS} has elapsed since the last animation finished.
     */
    public static boolean shouldExtractNow(
        boolean animActive,
        boolean lockedAndInteractive,
        long sinceAnimEndMs
    ) {
        if (animActive) return false;
        if (lockedAndInteractive) return false;
        return sinceAnimEndMs >= IDLE_DEFER_MS;
    }

    /** Returns true when the on-disk cached wallpaper already matches the current source stamp. */
    public static boolean isStampUnchanged(String savedStamp, String currentStamp, boolean cachedFileExists) {
        if (!cachedFileExists) return false;
        if (savedStamp == null || savedStamp.isEmpty()) return false;
        if (currentStamp == null || currentStamp.isEmpty()) return false;
        return savedStamp.equals(currentStamp);
    }
}
