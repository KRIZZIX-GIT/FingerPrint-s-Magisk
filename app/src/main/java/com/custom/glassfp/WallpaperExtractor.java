package com.custom.glassfp;

import android.app.WallpaperManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.ParcelFileDescriptor;
import android.os.Process;
import android.util.Log;
import android.view.WindowManager;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Extracts the current lockscreen wallpaper (falling back to the home/system wallpaper)
 * without requiring the user to upload a photo.
 *
 * Step A: WallpaperManager.getWallpaperFile(FLAG_LOCK) -> FLAG_SYSTEM -> getDrawable()/peekDrawable().
 * Step B: if root mode is enabled, read /data/system/users/<userId>/wallpaper_lock* via Magisk su.
 */
public final class WallpaperExtractor {

    public static final String TAG = "GlassFP-RootTouch";
    public static final String SOURCE_FILE = "wallpaper_source.png";

    private WallpaperExtractor() {}

    public static final class Result {
        public final Bitmap bitmap;
        public final String source;
        Result(Bitmap bitmap, String source) {
            this.bitmap = bitmap;
            this.source = source;
        }
    }

    public static int currentUserId() {
        try {
            int id = Process.myUid() / 100000;
            return id >= 0 ? id : 0;
        } catch (Throwable t) {
            return 0;
        }
    }

    /** Root wallpaper candidates, lockscreen first, for the given user (plus user 0 fallback). */
    public static List<String> rootCandidates(int userId) {
        List<String> out = new ArrayList<>();
        addUserCandidates(out, userId);
        if (userId != 0) addUserCandidates(out, 0);
        return out;
    }

    private static void addUserCandidates(List<String> out, int userId) {
        String base = "/data/system/users/" + userId + "/";
        out.add(base + "wallpaper_lock");
        out.add(base + "wallpaper_lock_orig");
        out.add(base + "wallpaper");
        out.add(base + "wallpaper_orig");
    }

    /** Picks the first candidate present in the newline-separated list of existing non-empty files. */
    public static String selectRootPath(List<String> candidates, String existingListing) {
        if (existingListing == null) return null;
        List<String> existing = new ArrayList<>();
        for (String line : existingListing.split("\r?\n")) {
            String t = line.trim();
            if (!t.isEmpty()) existing.add(t);
        }
        for (String c : candidates) {
            if (existing.contains(c)) return c;
        }
        return null;
    }

    /** Center-crop rectangle (in source pixels) that maps the source onto dstW x dstH. */
    /** Returns {left, top, right, bottom} in source pixels. */
    public static int[] centerCropRect(int srcW, int srcH, int dstW, int dstH) {
        if (srcW <= 0 || srcH <= 0 || dstW <= 0 || dstH <= 0) return new int[]{0, 0, Math.max(0, srcW), Math.max(0, srcH)};
        float srcAspect = (float) srcW / srcH;
        float dstAspect = (float) dstW / dstH;
        if (srcAspect > dstAspect) {
            int cropW = Math.max(1, Math.round(srcH * dstAspect));
            int left = (srcW - cropW) / 2;
            return new int[]{left, 0, left + cropW, srcH};
        } else {
            int cropH = Math.max(1, Math.round(srcW / dstAspect));
            int top = (srcH - cropH) / 2;
            return new int[]{0, top, srcW, top + cropH};
        }
    }

    public static Bitmap centerCrop(Bitmap src, int dstW, int dstH) {
        if (src == null) return null;
        int[] cr = centerCropRect(src.getWidth(), src.getHeight(), dstW, dstH);
        Rect crop = new Rect(cr[0], cr[1], cr[2], cr[3]);
        Bitmap out = Bitmap.createBitmap(dstW, dstH, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG);
        c.drawBitmap(src, crop, new Rect(0, 0, dstW, dstH), p);
        return out;
    }

    public static int[] screenSize(Context ctx) {
        try {
            WindowManager wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
            Rect b = wm.getMaximumWindowMetrics().getBounds();
            if (b.width() > 0 && b.height() > 0) return new int[]{b.width(), b.height()};
        } catch (Throwable ignored) {}
        android.util.DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
        return new int[]{dm.widthPixels, dm.heightPixels};
    }

    static int sampleSize(int w, int h, int reqW, int reqH) {
        int sample = 1;
        while ((w / (sample * 2)) >= reqW && (h / (sample * 2)) >= reqH) sample *= 2;
        return sample;
    }

    private static Bitmap decodeFileSampled(File f, int reqW, int reqH) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        if (o.outWidth <= 0 || o.outHeight <= 0) return null;
        o.inSampleSize = sampleSize(o.outWidth, o.outHeight, reqW, reqH);
        o.inJustDecodeBounds = false;
        o.inPreferredConfig = Bitmap.Config.ARGB_8888;
        return BitmapFactory.decodeFile(f.getAbsolutePath(), o);
    }

    private static Bitmap decodePfd(ParcelFileDescriptor pfd, File tmp, int reqW, int reqH) {
        if (pfd == null) return null;
        try (ParcelFileDescriptor p = pfd;
             InputStream in = new ParcelFileDescriptor.AutoCloseInputStream(p);
             FileOutputStream fos = new FileOutputStream(tmp)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) fos.write(buf, 0, n);
        } catch (Throwable t) {
            Log.i(TAG, "wallpaper pfd copy failed: " + t);
            return null;
        }
        return decodeFileSampled(tmp, reqW, reqH);
    }

    @SuppressWarnings("MissingPermission")
    static Bitmap fromApi(Context ctx, int reqW, int reqH, String[] sourceOut) {
        WallpaperManager wpm = WallpaperManager.getInstance(ctx);
        File tmp = new File(ctx.getFilesDir(), "wallpaper_api_tmp.img");
        try {
            Bitmap b = decodePfd(wpm.getWallpaperFile(WallpaperManager.FLAG_LOCK), tmp, reqW, reqH);
            if (b != null) { sourceOut[0] = "api-lock"; return b; }
        } catch (Throwable t) {
            Log.i(TAG, "getWallpaperFile(FLAG_LOCK) failed: " + t.getClass().getSimpleName());
        }
        try {
            Bitmap b = decodePfd(wpm.getWallpaperFile(WallpaperManager.FLAG_SYSTEM), tmp, reqW, reqH);
            if (b != null) { sourceOut[0] = "api-system"; return b; }
        } catch (Throwable t) {
            Log.i(TAG, "getWallpaperFile(FLAG_SYSTEM) failed: " + t.getClass().getSimpleName());
        } finally {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
        }
        try {
            Drawable d = wpm.getDrawable();
            if (d == null) d = wpm.peekDrawable();
            if (d != null) {
                int w = d.getIntrinsicWidth() > 0 ? d.getIntrinsicWidth() : reqW;
                int h = d.getIntrinsicHeight() > 0 ? d.getIntrinsicHeight() : reqH;
                // Render at source aspect, limited to ~2x screen, then center-crop later.
                float s = Math.min(1f, Math.max((float) reqW * 2 / w, (float) reqH * 2 / h));
                int bw = Math.max(1, Math.round(w * s));
                int bh = Math.max(1, Math.round(h * s));
                Bitmap bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(bmp);
                d.setBounds(0, 0, bw, bh);
                d.draw(c);
                sourceOut[0] = "api-drawable";
                return bmp;
            }
        } catch (Throwable t) {
            Log.i(TAG, "WallpaperManager.getDrawable failed: " + t.getClass().getSimpleName());
        }
        return null;
    }

    private static final String PREF_WALLPAPER_STAMP = "last_wallpaper_stamp";

    /** Text root command through the single persistent root shell (no new su session). */
    private static String runSu(String cmd, long timeoutMs) {
        return RootShell.exec(cmd, timeoutMs);
    }

    /**
     * Reads a cheap path+mtime+size stamp of the active root wallpaper candidate via a single stat.
     * Avoids copying, decoding, cropping, and re-encoding PNG when the wallpaper has not changed.
     */
    static String readRootWallpaperStamp() {
        List<String> candidates = rootCandidates(currentUserId());
        StringBuilder cmd = new StringBuilder("for f in");
        for (String c : candidates) cmd.append(' ').append(c);
        cmd.append("; do if [ -s \"$f\" ]; then stat -c '%n|%Y|%s' \"$f\" 2>/dev/null || ls -l \"$f\"; break; fi; done");
        String out = runSu(cmd.toString(), 4000);
        return out == null ? null : out.trim();
    }

    static Bitmap fromRoot(Context ctx, int reqW, int reqH, String[] sourceOut) {
        List<String> candidates = rootCandidates(currentUserId());
        StringBuilder loop = new StringBuilder("for f in");
        for (String c : candidates) loop.append(' ').append(c);
        loop.append("; do if [ -s \"$f\" ]; then echo \"$f\"; fi; done");
        String listing = runSu(loop.toString(), 8000);
        String path = selectRootPath(candidates, listing);
        if (path == null) {
            Log.i(TAG, "root wallpaper: no candidate found (listing=" + (listing == null ? "null" : listing.trim()) + ")");
            return null;
        }
        File tmp = new File(ctx.getFilesDir(), "wallpaper_root_tmp.img");
        try {
            // Binary read through the persistent root shell (base64 framed), no new su session.
            byte[] data = RootShell.execBinary("cat " + path, 10_000);
            if (data == null || data.length == 0) {
                Log.i(TAG, "root wallpaper read failed: empty");
                return null;
            }
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                fos.write(data);
            }
            Bitmap b = decodeFileSampled(tmp, reqW, reqH);
            if (b != null) sourceOut[0] = "root:" + path;
            return b;
        } catch (Throwable t) {
            Log.i(TAG, "root wallpaper read failed: " + t);
            return null;
        } finally {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
        }
    }

    /**
     * Extracts and center-crops the lockscreen wallpaper to the screen size.
     * Root reads the system wallpaper files directly; WallpaperManager is only a fallback.
     */
    public static synchronized Result extract(Context ctx) {
        int[] sz = screenSize(ctx);
        int sw = sz[0], sh = sz[1];
        String[] src = new String[]{"none"};
        Bitmap raw = fromRoot(ctx, sw, sh, src);
        if (raw == null) raw = fromApi(ctx, sw, sh, src);
        if (raw == null) {
            Log.i(TAG, "wallpaper extract: no source available");
            return null;
        }
        Bitmap cropped = centerCrop(raw, sw, sh);
        if (cropped != raw && !raw.isRecycled()) raw.recycle();
        Log.i(TAG, "wallpaper extract: source=" + src[0] + " -> " + sw + "x" + sh);
        return new Result(cropped, src[0]);
    }

    /**
     * Extracts and saves the wallpaper only if its source stamp changed (or no cached file exists).
     * Returns null when the existing cached wallpaper is already up to date.
     */
    public static synchronized Bitmap extractAndSaveIfChanged(Context ctx) {
        if (hasCustomWallpaper(ctx)) return null;
        File cached = new File(ctx.getFilesDir(), SOURCE_FILE);
        String savedStamp = PrefsHelper.getPrefs(ctx).getString(PREF_WALLPAPER_STAMP, "");
        String currentStamp = readRootWallpaperStamp();
        if (WallpaperRefreshPolicy.isStampUnchanged(savedStamp, currentStamp, cached.exists())) {
            return null;
        }
        Bitmap bmp = extractAndSave(ctx);
        if (bmp != null && currentStamp != null && !currentStamp.isEmpty()) {
            PrefsHelper.getPrefs(ctx).edit().putString(PREF_WALLPAPER_STAMP, currentStamp).apply();
        }
        return bmp;
    }

    public static synchronized Bitmap extractAndSave(Context ctx) {
        Result r = extract(ctx);
        if (r == null || r.bitmap == null) return null;
        if (hasCustomWallpaper(ctx)) return r.bitmap;
        save(ctx, r.bitmap);
        String stamp = readRootWallpaperStamp();
        if (stamp != null && !stamp.isEmpty()) {
            PrefsHelper.getPrefs(ctx).edit().putString(PREF_WALLPAPER_STAMP, stamp).apply();
        }
        return r.bitmap;
    }

    public static synchronized void save(Context ctx, Bitmap bmp) {
        File out = new File(ctx.getFilesDir(), SOURCE_FILE);
        File tmp = new File(ctx.getFilesDir(), SOURCE_FILE + ".tmp");
        try (FileOutputStream fos = new FileOutputStream(tmp)) {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
            fos.flush();
        } catch (Throwable t) {
            Log.i(TAG, "wallpaper save failed: " + t);
            return;
        }
        if (!tmp.renameTo(out)) {
            //noinspection ResultOfMethodCallIgnored
            out.delete();
            //noinspection ResultOfMethodCallIgnored
            tmp.renameTo(out);
        }
    }

    public static Bitmap loadSaved(Context ctx) {
        File f = new File(ctx.getFilesDir(), SOURCE_FILE);
        if (!f.exists()) return null;
        int[] sz = screenSize(ctx);
        Bitmap b = decodeFileSampled(f, sz[0], sz[1]);
        if (b == null) return null;
        Bitmap c = centerCrop(b, sz[0], sz[1]);
        if (c != b) b.recycle();
        return c;
    }

    public static boolean hasCustomWallpaper(Context ctx) {
        return PrefsHelper.getPrefs(ctx).getBoolean("has_custom_wallpaper", false);
    }
}
