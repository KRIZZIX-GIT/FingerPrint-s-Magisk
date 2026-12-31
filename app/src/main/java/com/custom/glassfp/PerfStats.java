package com.custom.glassfp;

import android.util.Log;

import java.util.Arrays;
import java.util.Locale;

/**
 * Lightweight debug-only frame timing & trigger-to-first-frame latency logger.
 * Completely inactive (zero allocations, zero log output) when {@link #DEBUG_PERF} is false.
 */
public final class PerfStats {
    public static final String TAG = "GlassFP-Perf";
    public static final boolean DEBUG_PERF = BuildConfig.DEBUG_PERF;

    /** Logs root process spawns and durations in perf/debug builds only (no-op in release). */
    public static void logRootExec(String label, long startNs) {
        if (!DEBUG_PERF) return;
        float ms = Math.max(0f, (System.nanoTime() - startNs) / 1_000_000f);
        Log.i(TAG, String.format(Locale.US, "root-exec dur=%.2fms cmd=%s", ms, label));
    }

    private static final int MAX_FRAMES = 512;

    private final float[] frameDeltasMs = DEBUG_PERF ? new float[MAX_FRAMES] : null;
    private int frameCount = 0;
    private long lastFrameNs = 0L;
    private long animStartNs = 0L;
    private long pendingTriggerNs = 0L;
    private String pendingSource = "";
    private boolean pendingPrewarmed = false;
    private int activeMode = -1;
    private boolean hadOverlap = false;

    public void onTrigger(long triggerNs, String source, boolean prewarmed, int mode) {
        if (!DEBUG_PERF) return;
        pendingTriggerNs = triggerNs;
        pendingSource = source != null ? source : "unknown";
        pendingPrewarmed = prewarmed;
        activeMode = mode;
        if (frameCount == 0) {
            lastFrameNs = 0L;
            animStartNs = triggerNs;
            hadOverlap = false;
        }
    }

    public void onFrame(long nowNs, int mode, boolean overlap) {
        if (!DEBUG_PERF) return;
        activeMode = mode;
        if (overlap) hadOverlap = true;
        if (pendingTriggerNs > 0L) {
            float latencyMs = Math.max(0f, (nowNs - pendingTriggerNs) / 1_000_000f);
            Log.i(TAG, String.format(Locale.US,
                "trigger-to-first-frame=%.2fms source=%s prewarmed=%s mode=%d",
                latencyMs, pendingSource, pendingPrewarmed, mode));
            pendingTriggerNs = 0L;
        }
        if (lastFrameNs > 0L && frameCount < MAX_FRAMES) {
            frameDeltasMs[frameCount++] = Math.max(0f, (nowNs - lastFrameNs) / 1_000_000f);
        }
        lastFrameNs = nowNs;
    }

    public void onAnimationEnd(long nowNs) {
        if (!DEBUG_PERF) return;
        if (frameCount <= 0) {
            lastFrameNs = 0L;
            hadOverlap = false;
            return;
        }
        float sum = 0f;
        float max = 0f;
        int jank120 = 0;
        int jank60 = 0;
        for (int i = 0; i < frameCount; i++) {
            float d = frameDeltasMs[i];
            sum += d;
            if (d > max) max = d;
            if (d > 8.5f) jank120++;
            if (d > 16.8f) jank60++;
        }
        float avg = sum / frameCount;
        float[] sorted = Arrays.copyOf(frameDeltasMs, frameCount);
        Arrays.sort(sorted);
        float p95 = sorted[Math.min(frameCount - 1, Math.round((frameCount - 1) * 0.95f))];
        float durMs = animStartNs > 0L ? (nowNs - animStartNs) / 1_000_000f : sum;
        Log.i(TAG, String.format(Locale.US,
            "anim-summary mode=%d frames=%d avg=%.2fms p95=%.2fms max=%.2fms jank120=%d jank60=%d overlap=%s dur=%.0fms",
            activeMode, frameCount + 1, avg, p95, max, jank120, jank60, hadOverlap, durMs));
        frameCount = 0;
        lastFrameNs = 0L;
        animStartNs = 0L;
        hadOverlap = false;
    }
}
