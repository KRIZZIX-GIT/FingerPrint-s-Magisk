package com.custom.glassfp;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Process-wide bitmap cache for emoji burst particles and their soft radial halo.
 *
 * Pre-renders each unique emoji glyph once per quantized bucket size and draws it as a GPU texture
 * quad during the animation, eliminating per-frame RadialGradient allocations, FontMetrics
 * allocations, and continuous-size color-emoji glyph rasterization in Skia.
 */
public final class EmojiBitmapCache {
    static final int MAX_ENTRIES = 64;
    static final int MIN_BUCKET_PX = 48;
    static final int MAX_BUCKET_PX = 160;
    static final int BUCKET_STEP_PX = 16;
    private static final int HALO_TEX_SIZE = 128;

    private static final LinkedHashMap<String, Bitmap> GLYPH_CACHE =
        new LinkedHashMap<>(32, 0.75f, true);
    private static Bitmap haloBitmap;
    private static Paint renderPaint;

    private EmojiBitmapCache() {}

    /**
     * Quantizes a desired glyph pixel size to a bounded multiple of {@link #BUCKET_STEP_PX}.
     * Pure Java so it can be unit-tested without Android runtime.
     */
    public static int bucketSizePx(float rawSizePx) {
        if (!(rawSizePx > 0f) || Float.isNaN(rawSizePx) || Float.isInfinite(rawSizePx)) {
            return MIN_BUCKET_PX;
        }
        int rounded = Math.round(rawSizePx / BUCKET_STEP_PX) * BUCKET_STEP_PX;
        if (rounded < MIN_BUCKET_PX) return MIN_BUCKET_PX;
        if (rounded > MAX_BUCKET_PX) return MAX_BUCKET_PX;
        return rounded;
    }

    /** Stable cache key combining glyph string and quantized bucket size. */
    public static String cacheKey(String glyph, int bucketPx) {
        return (glyph == null ? "" : glyph) + "@" + bucketPx;
    }

    /** Returns a cached ARGB_8888 bitmap containing the centered emoji glyph at {@code bucketPx}. */
    public static synchronized Bitmap getGlyph(String glyph, int bucketPx) {
        if (glyph == null || glyph.isEmpty()) return null;
        int size = bucketSizePx(bucketPx);
        String key = cacheKey(glyph, size);
        Bitmap existing = GLYPH_CACHE.get(key);
        if (existing != null && !existing.isRecycled()) {
            return existing;
        }
        Bitmap bmp = renderGlyphBitmap(glyph, size);
        if (bmp != null) {
            GLYPH_CACHE.put(key, bmp);
            trimIfNeeded();
        }
        return bmp;
    }

    /** Pre-warms bitmaps for every unique glyph in {@code glyphs} plus the shared halo texture. */
    public static synchronized void prewarm(Iterable<String> glyphs, int bucketPx) {
        getHalo();
        if (glyphs == null) return;
        int size = bucketSizePx(bucketPx);
        for (String g : glyphs) {
            if (g != null && !g.isEmpty()) {
                getGlyph(g, size);
            }
        }
    }

    /** Shared pre-rendered radial glow halo texture (drawn with Paint.setAlpha per particle). */
    public static synchronized Bitmap getHalo() {
        if (haloBitmap != null && !haloBitmap.isRecycled()) {
            return haloBitmap;
        }
        try {
            Bitmap bmp = Bitmap.createBitmap(HALO_TEX_SIZE, HALO_TEX_SIZE, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            float half = HALO_TEX_SIZE * 0.5f;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setStyle(Paint.Style.FILL);
            p.setShader(new RadialGradient(
                half, half, half,
                Color.argb(87, 220, 240, 255),
                Color.argb(0, 220, 240, 255),
                Shader.TileMode.CLAMP
            ));
            c.drawCircle(half, half, half, p);
            haloBitmap = bmp;
            return bmp;
        } catch (Throwable t) {
            return null;
        }
    }

    private static Bitmap renderGlyphBitmap(String glyph, int glyphPx) {
        // Add 25% padding around the glyph so wide/tall emojis never clip on the bitmap edges.
        int texSize = Math.max(32, Math.round(glyphPx * 1.28f));
        try {
            Bitmap bmp = Bitmap.createBitmap(texSize, texSize, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            if (renderPaint == null) {
                renderPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                renderPaint.setTextAlign(Paint.Align.CENTER);
            }
            renderPaint.setAlpha(255);
            renderPaint.setTextSize(glyphPx);
            Paint.FontMetrics fm = renderPaint.getFontMetrics();
            float cy = texSize * 0.5f - (fm.ascent + fm.descent) * 0.5f;
            c.drawText(glyph, texSize * 0.5f, cy, renderPaint);
            return bmp;
        } catch (Throwable t) {
            return null;
        }
    }

    private static void trimIfNeeded() {
        while (GLYPH_CACHE.size() > MAX_ENTRIES) {
            Iterator<Map.Entry<String, Bitmap>> it = GLYPH_CACHE.entrySet().iterator();
            if (!it.hasNext()) break;
            Map.Entry<String, Bitmap> eldest = it.next();
            it.remove();
            // Do not synchronously recycle: RenderThread may still reference the texture in-flight.
        }
    }
}
