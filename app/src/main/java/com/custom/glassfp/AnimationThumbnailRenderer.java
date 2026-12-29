package com.custom.glassfp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.PixelFormat;
import android.graphics.RecordingCanvas;
import android.graphics.RenderNode;
import android.hardware.HardwareBuffer;
import android.media.Image;
import android.media.ImageReader;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;
import android.util.LruCache;
import android.view.View;

import java.nio.ByteBuffer;

/**
 * Renders one representative frame of each catalog animation into a small cached bitmap.
 * A single off-screen LiquidDropView (one pair of RuntimeShaders) is reused for every thumbnail and
 * drawn through a HardwareRenderer on a background thread, so the catalog grid only shows ImageViews.
 */
public final class AnimationThumbnailRenderer {
    private static final String TAG = "GlassFP-Thumbs";
    public static final float FRAME_PROGRESS = 0.45f;

    public interface Callback {
        /** Called on the main thread when a thumbnail is ready. */
        void onThumbnail(int id, Bitmap bitmap);
    }

    private static final LruCache<Long, Bitmap> CACHE = new LruCache<Long, Bitmap>(6 * 1024 * 1024) {
        @Override protected int sizeOf(Long key, Bitmap value) {
            return value.getByteCount();
        }
    };

    private final Context app;
    private final Handler main = new Handler(android.os.Looper.getMainLooper());
    private HandlerThread thread;
    private Handler worker;
    private volatile boolean closed = false;
    private volatile int generation = 0;

    // Worker-thread only.
    private LiquidDropView view;
    private ImageReader reader;
    private android.graphics.HardwareRenderer renderer;
    private RenderNode node;
    private int size = 0;
    private boolean broken = false;

    public AnimationThumbnailRenderer(Context context) {
        this.app = context.getApplicationContext();
    }

    private static long key(int id, int size, Bitmap wallpaper) {
        long wp = wallpaper == null ? 0L : (System.identityHashCode(wallpaper) & 0xFFFFFFFFL);
        return ((long) id << 48) ^ ((long) size << 32) ^ wp;
    }

    public static Bitmap cached(int id, int size, Bitmap wallpaper) {
        Bitmap b = CACHE.get(key(id, size, wallpaper));
        return b != null && !b.isRecycled() ? b : null;
    }

    /** Queues rendering of the given ids (in order). Already cached ids are delivered immediately. */
    public synchronized void request(final int[] ids, final int px, final Bitmap wallpaper, final Callback cb) {
        if (closed) return;
        if (thread == null) {
            thread = new HandlerThread("GlassFP-Thumbs", android.os.Process.THREAD_PRIORITY_BACKGROUND);
            thread.start();
            worker = new Handler(thread.getLooper());
        }
        final int gen = ++generation;
        worker.post(() -> {
            for (int id : ids) {
                if (closed || gen != generation) return;
                Bitmap b = cached(id, px, wallpaper);
                if (b == null) {
                    b = render(id, px, wallpaper);
                    if (b != null) CACHE.put(key(id, px, wallpaper), b);
                }
                if (b == null) continue;
                final Bitmap ready = b;
                final int fid = id;
                main.post(() -> {
                    if (!closed) cb.onThumbnail(fid, ready);
                });
            }
        });
    }

    /** Drops pending work (e.g. when the dialog closes); cached bitmaps are kept. */
    public void cancelPending() {
        generation++;
    }

    public synchronized void close() {
        closed = true;
        generation++;
        if (worker != null) worker.post(this::releaseGpu);
        if (thread != null) thread.quitSafely();
        thread = null;
        worker = null;
    }

    private void releaseGpu() {
        try { if (renderer != null) renderer.destroy(); } catch (Throwable ignored) {}
        try { if (reader != null) reader.close(); } catch (Throwable ignored) {}
        renderer = null;
        reader = null;
        node = null;
        view = null;
    }

    private boolean ensureGpu(int px, Bitmap wallpaper) {
        if (broken) return false;
        if (renderer != null && size == px) return true;
        releaseGpu();
        try {
            size = px;
            reader = ImageReader.newInstance(px, px, PixelFormat.RGBA_8888, 2,
                HardwareBuffer.USAGE_GPU_COLOR_OUTPUT | HardwareBuffer.USAGE_CPU_READ_OFTEN);
            renderer = new android.graphics.HardwareRenderer();
            renderer.setSurface(reader.getSurface());
            renderer.setOpaque(true);
            node = new RenderNode("fp-thumb");
            node.setPosition(0, 0, px, px);
            renderer.setContentRoot(node);
            view = new LiquidDropView(app);
            view.setThumbnailMode(true);
            if (wallpaper != null && !wallpaper.isRecycled()) view.setThumbnailWallpaper(wallpaper);
            int spec = View.MeasureSpec.makeMeasureSpec(px, View.MeasureSpec.EXACTLY);
            view.measure(spec, spec);
            view.layout(0, 0, px, px);
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "offscreen renderer unavailable: " + t);
            broken = true;
            releaseGpu();
            return false;
        }
    }

    private Bitmap render(int id, int px, Bitmap wallpaper) {
        if (!ensureGpu(px, wallpaper)) return null;
        try {
            // Drain stale images.
            Image stale;
            while ((stale = reader.acquireLatestImage()) != null) stale.close();
            view.setAnimMode(id);
            view.setThumbnailProgress(FRAME_PROGRESS);
            RecordingCanvas rc = node.beginRecording(px, px);
            rc.drawColor(0xFF08090C);
            view.draw(rc);
            node.endRecording();
            renderer.createRenderRequest().setWaitForPresent(true).syncAndDraw();
            Image img = null;
            for (int i = 0; i < 20 && img == null; i++) {
                img = reader.acquireNextImage();
                if (img == null) android.os.SystemClock.sleep(5L);
            }
            if (img == null) return null;
            try {
                Image.Plane plane = img.getPlanes()[0];
                ByteBuffer buf = plane.getBuffer();
                int rowStride = plane.getRowStride();
                int pixelStride = plane.getPixelStride();
                Bitmap out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
                if (pixelStride == 4 && rowStride == px * 4) {
                    buf.rewind();
                    out.copyPixelsFromBuffer(buf);
                } else {
                    int[] row = new int[px];
                    for (int y = 0; y < px; y++) {
                        for (int x = 0; x < px; x++) {
                            int o = y * rowStride + x * pixelStride;
                            int r = buf.get(o) & 0xFF, g = buf.get(o + 1) & 0xFF, b = buf.get(o + 2) & 0xFF;
                            row[x] = 0xFF000000 | (r << 16) | (g << 8) | b;
                        }
                        out.setPixels(row, 0, px, 0, y, px, 1);
                    }
                }
                return out;
            } finally {
                img.close();
            }
        } catch (Throwable t) {
            Log.w(TAG, "thumbnail render failed for " + id + ": " + t);
            return null;
        }
    }
}
