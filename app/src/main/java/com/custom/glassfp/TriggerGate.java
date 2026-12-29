package com.custom.glassfp;

/**
 * Single gate that every animation trigger source goes through, so one physical finger press
 * starts exactly one animation instance even when several sources report the same press
 * (outside-touch watcher, accessibility fingerprint signals, raw touch, UDFPS down / acquired /
 * AUTH_SUCCEEDED, ACTION_SCREEN_ON replay of an AOD touch, display callbacks).
 *
 * A new animation may start only for a new press session:
 *  - a finger-down reported after the previous finger-up (sources that see releases), or
 *  - where no finger-up is visible, a trigger event that arrives after a quiet gap of
 *    {@link #QUIET_GAP_MS} since the last trigger event of ANY source.
 * Every other event of the same press only continues the current instance.
 *
 * The unlock transition never starts a new instance while one is running, and duplicate unlock
 * notifications arriving within {@link #UNLOCK_DEDUPE_MS} are ignored.
 *
 * Pure Java (no Android dependencies) so it is unit-testable; callers log {@link #lastDecision()}.
 */
public final class TriggerGate {
    public static final String TAG = "GlassFP-Trigger";
    public static final long QUIET_GAP_MS = 480L;
    /** A finger-down this soon after a release is treated as contact bounce, not a new press. */
    public static final long RELEASE_BOUNCE_MS = 60L;
    /** Duplicate unlock callbacks (e.g. DisplayListener + A11y + USER_PRESENT) within this window are deduped. */
    public static final long UNLOCK_DEDUPE_MS = 350L;

    private boolean sessionOpen = false;
    private boolean fingerDown = false;
    private boolean releasedSinceStart = false;
    private long lastEventMs = -1L;
    private long lastReleaseMs = -1L;
    private long lastUnlockStartMs = -1L;
    private int starts = 0;
    private String lastDecision = "";

    private static boolean within(long from, long now, long window) {
        return from >= 0L && now >= from && now - from < window;
    }

    private boolean decide(String source, String kind, long now, boolean downEdge) {
        boolean start;
        String why;
        if (!sessionOpen) {
            start = true;
            why = "first-press";
        } else if (fingerDown && !(downEdge && !within(lastEventMs, now, QUIET_GAP_MS))) {
            start = false;
            why = "finger-still-down";
        } else if (fingerDown) {
            // Finger-down after a long silence although no release was reported: assume the
            // release was missed and treat this as a new press.
            start = true;
            why = "down-after-missed-up";
        } else if (downEdge && releasedSinceStart && !within(lastReleaseMs, now, RELEASE_BOUNCE_MS)) {
            start = true;
            why = "down-after-up";
        } else if (!within(lastEventMs, now, QUIET_GAP_MS)) {
            start = true;
            why = "quiet-gap";
        } else {
            start = false;
            why = "same-press";
        }
        if (start) {
            sessionOpen = true;
            releasedSinceStart = false;
            starts++;
        }
        if (downEdge) {
            fingerDown = true;
            releasedSinceStart = false;
        }
        lastEventMs = now;
        lastDecision = source + "/" + kind + " -> " + (start ? "START" : "CONTINUE") + " (" + why + ")"
            + " starts=" + starts;
        return start;
    }

    /** Finger-down from a source that also reports the release (raw touch, UDFPS). */
    public boolean onFingerDown(String source, long now) {
        return decide(source, "down", now, true);
    }

    /** Trigger from a source without a reliable release (outside touch, a11y signal, auth result, replay). */
    public boolean onSignal(String source, long now) {
        return decide(source, "signal", now, false);
    }

    /** Finger lifted / attempt finished: the next finger-down is a new press. */
    public void onFingerUp(String source, long now) {
        fingerDown = false;
        if (sessionOpen) releasedSinceStart = true;
        lastReleaseMs = now;
        // A release is not a trigger event: it does not extend the quiet gap.
        lastDecision = source + "/up -> RELEASE";
    }

    /**
     * Unlock transition onto the home screen. Returns true only if no instance is running,
     * no unlock transition already started within {@link #UNLOCK_DEDUPE_MS}, and one must be started;
     * a running instance is always continued, never duplicated.
     */
    public boolean onUnlockTransition(String source, long now, boolean instanceRunning) {
        if (instanceRunning) {
            lastDecision = source + "/unlock -> CONTINUE (running)";
            return false;
        }
        if (within(lastUnlockStartMs, now, UNLOCK_DEDUPE_MS)) {
            lastDecision = source + "/unlock -> DEDUPED (within " + UNLOCK_DEDUPE_MS + "ms)";
            return false;
        }
        lastUnlockStartMs = now;
        starts++;
        lastDecision = source + "/unlock -> START (nothing running) starts=" + starts;
        return true;
    }

    /** New lock session (screen off). */
    public void reset() {
        sessionOpen = false;
        fingerDown = false;
        releasedSinceStart = false;
        lastEventMs = -1L;
        lastReleaseMs = -1L;
        lastUnlockStartMs = -1L;
    }

    public String lastDecision() { return lastDecision; }
    public int startCount() { return starts; }
    public boolean isFingerDown() { return fingerDown; }
}
