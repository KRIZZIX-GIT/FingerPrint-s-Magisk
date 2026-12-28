package com.custom.glassfp;

/** Pure timing calculation shared by every animation preview and overlay. */
public final class AnimationTiming {
    public static final int TAIL_NORMAL = 0;
    public static final int TAIL_FADE_OUT = 1;
    public static final int TAIL_SPEED_UP = 2;
    public static final float MIN_SPEED = 0.5f;
    public static final float MAX_SPEED = 2.5f;
    public static final int MIN_DELAY_MS = 300;
    public static final int MAX_DELAY_MS = 2000;
    public static final int DEFAULT_DELAY_MS = 800;
    public static final float FADE_DURATION_MS = 280f;
    public static final float TAIL_ACCELERATION = 2.8f;

    public static final class Frame {
        public float progress;
        public float alpha;
        public boolean finished;

        Frame set(float p, float a, boolean f) {
            progress = p;
            alpha = a;
            finished = f;
            return this;
        }
    }

    private AnimationTiming() {}

    public static float clampSpeed(float speed) {
        if (Float.isNaN(speed) || Float.isInfinite(speed)) return 1f;
        return Math.max(MIN_SPEED, Math.min(MAX_SPEED, speed));
    }

    public static int normalizeMode(int mode) {
        return mode == TAIL_FADE_OUT || mode == TAIL_SPEED_UP ? mode : TAIL_NORMAL;
    }

    public static int normalizeDelay(int delayMs) {
        int clamped = Math.max(MIN_DELAY_MS, Math.min(MAX_DELAY_MS, delayMs));
        return Math.round(clamped / 100f) * 100;
    }

    public static Frame computeFrame(float elapsedMs, float baseDurationMs, float animSpeed,
                                     int tailMode, int tailDelayMs) {
        return computeFrame(elapsedMs, baseDurationMs, animSpeed, tailMode, tailDelayMs, new Frame());
    }

    /** Allocation-free variant for the drawing loop. */
    public static Frame computeFrame(float elapsedMs, float baseDurationMs, float animSpeed,
                                     int tailMode, int tailDelayMs, Frame out) {
        float elapsed = Float.isNaN(elapsedMs) ? 0f : Math.max(0f, elapsedMs);
        float duration = baseDurationMs > 0f ? baseDurationMs : 1f;
        float speed = clampSpeed(animSpeed);
        int mode = normalizeMode(tailMode);
        float delay = normalizeDelay(tailDelayMs);
        float playback = elapsed;
        float alpha = 1f;

        if (elapsed >= delay) {
            float after = elapsed - delay;
            if (mode == TAIL_SPEED_UP) {
                playback = delay + after * TAIL_ACCELERATION;
            } else if (mode == TAIL_FADE_OUT) {
                alpha = Math.max(0f, 1f - after / FADE_DURATION_MS);
            }
        }
        float progress = Math.min(1f, playback * speed / duration);
        boolean finished = progress >= 1f || (mode == TAIL_FADE_OUT && elapsed >= delay + FADE_DURATION_MS);
        if (finished) {
            alpha = 0f;
        }
        return out.set(progress, alpha, finished);
    }
}
