package com.custom.glassfp;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

import java.io.File;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Root-only unlock animation renderer. Enabled automatically by the Magisk module. */
public class TouchDetectorOverlayService extends AccessibilityService {
    public static final int SCANNER_OPTICAL = 0;
    public static final int SCANNER_ULTRASONIC = 1;
    public static final String ACTION_RELOAD_MONITOR = "com.custom.glassfp.ACTION_RELOAD_MONITOR";
    public static final String ACTION_REFRESH_WALLPAPER = "com.custom.glassfp.ACTION_REFRESH_WALLPAPER";
    private static final String TAG = "GlassFP-RootTouch";
    private static final long WALLPAPER_SYNC_MS = 60_000L;
    private static final long TOUCH_COOLDOWN_MS = 650L;

    private static volatile boolean connected = false;
    private static volatile boolean monitorRunning = false;
    private static volatile boolean udfpsRunning = false;

    public static boolean isUdfpsRunning() { return udfpsRunning; }

    public static boolean isConnected() { return connected; }
    public static boolean isMonitorRunning() { return monitorRunning; }

    private WindowManager wm;
    private KeyguardManager km;
    private PowerManager pm;
    private LiquidDropView dropView;
    private WindowManager.LayoutParams dropParams;
    private RootTouchMonitor monitor;
    private UdfpsSensorMonitor udfps;
    private boolean awaitingLateAuth = false;
    private long unlockedAtMs = 0L;

    private final Runnable endUnlockGrace = () -> {
        awaitingLateAuth = false;
        if (!isLocked() && isScreenOn()) stopUdfps();
    };
    private boolean receiverRegistered = false;
    private boolean isAttached = false;
    private boolean prevLocked = true;
    private boolean animActive = false;
    private boolean unlockHandled = false;
    private boolean blockedByNonFp = false;
    private boolean scannerTouched = false;
    private long lastTouchMs = 0L;
    private long lastAnimMs = 0L;
    private long animGen = 0L;
    private Bitmap wallpaperCache;

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService bgPool = Executors.newSingleThreadExecutor();

    private final Runnable lockscreenTimeoutRunnable = new Runnable() {
        @Override public void run() {
            if (!isLocked()) return;
            long elapsed = SystemClock.uptimeMillis() - lastAnimMs;
            if (dropView != null && dropView.isRunning() && elapsed < 3_500L) {
                uiHandler.postDelayed(this, 400L);
                return;
            }
            destroyOverlay("lockscreen-timeout");
        }
    };

    private final Runnable wallpaperSyncRunnable = new Runnable() {
        @Override public void run() {
            if (isScreenOn()) syncWallpaper();
            uiHandler.postDelayed(this, WALLPAPER_SYNC_MS);
        }
    };

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (intent == null || intent.getAction() == null) return;
            switch (intent.getAction()) {
                case Intent.ACTION_WALLPAPER_CHANGED:
                case ACTION_REFRESH_WALLPAPER:
                    syncWallpaper();
                    break;
                case ACTION_RELOAD_MONITOR:
                    Log.i(TAG, "reload requested");
                    stopMonitor();
                    syncMonitor(true);
                    loadWallpaperFromDisk();
                    break;
                case Intent.ACTION_SCREEN_ON: {
                    long now = SystemClock.uptimeMillis();
                    boolean recent = scannerTouched && lastTouchMs > 0L && (now - lastTouchMs) <= 1_500L;
                    long touchTime = lastTouchMs;
                    if (!isLocked() && prevLocked && !unlockHandled && !blockedByNonFp) {
                        onUnlocked();
                        syncWallpaper();
                        break;
                    }
                    if (unlockHandled && !isLocked()) {
                        syncMonitor(false);
                        break;
                    }
                    if (isLocked() && animActive && isAttached && dropView != null && dropView.isRunning()) {
                        // Preserve an animation that already started during the screen wake-up.
                        syncMonitor(false);
                        syncWallpaper();
                        break;
                    }
                    destroyOverlay("screen-on-reset");
                    resetState(isLocked());
                    syncMonitor(false);
                    if (prevLocked && recent) {
                        scannerTouched = true;
                        lastTouchMs = touchTime;
                        onLockscreenTouch();
                    }
                    syncWallpaper();
                    break;
                }
                case Intent.ACTION_SCREEN_OFF:
                    destroyOverlay("screen-off");
                    resetState(true);
                    // Keyguard state can lag right after screen off; always listen while off/AOD.
                    restartMonitor();
                    break;
                case Intent.ACTION_USER_PRESENT:
                    onUnlocked();
                    break;
                case Intent.ACTION_USER_UNLOCKED:
                    PrefsHelper.mirror(TouchDetectorOverlayService.this);
                    loadWallpaperFromDisk();
                    syncWallpaper();
                    stopMonitor();
                    syncMonitor(true);
                    break;
            }
        }
    };

    private void resetState(boolean locked) {
        if (locked && awaitingLateAuth) {
            awaitingLateAuth = false;
            uiHandler.removeCallbacks(endUnlockGrace);
        }
        prevLocked = locked;
        animActive = false;
        unlockHandled = false;
        blockedByNonFp = false;
        scannerTouched = false;
        lastTouchMs = 0L;
        lastAnimMs = 0L;
    }

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        pm = (PowerManager) getSystemService(POWER_SERVICE);
        connected = true;

        if (!receiverRegistered) {
            IntentFilter f = new IntentFilter();
            f.addAction(Intent.ACTION_SCREEN_ON);
            f.addAction(Intent.ACTION_SCREEN_OFF);
            f.addAction(Intent.ACTION_USER_PRESENT);
            f.addAction(Intent.ACTION_USER_UNLOCKED);
            f.addAction(Intent.ACTION_WALLPAPER_CHANGED);
            registerReceiver(receiver, f, Context.RECEIVER_EXPORTED);
            // Reload commands are limited to this app and root (root bypasses broadcast restrictions).
            IntentFilter cmd = new IntentFilter();
            cmd.addAction(ACTION_RELOAD_MONITOR);
            cmd.addAction(ACTION_REFRESH_WALLPAPER);
            registerReceiver(commandReceiver, cmd, Context.RECEIVER_NOT_EXPORTED);
            receiverRegistered = true;
        }
        uiHandler.removeCallbacks(wallpaperSyncRunnable);
        uiHandler.postDelayed(wallpaperSyncRunnable, WALLPAPER_SYNC_MS);

        DeviceCompatProfile.detect().log();
        PrefsHelper.mirror(this);
        loadWallpaperFromDisk();
        syncWallpaper();
        destroyOverlay("service-connected");
        resetState(isLocked() || !isScreenOn());
        restartMonitorIfNeeded();
    }

    private final BroadcastReceiver commandReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            receiver.onReceive(context, intent);
        }
    };

    private boolean isScreenOn() { return pm == null || pm.isInteractive(); }
    private boolean isLocked() { return km != null && km.isKeyguardLocked(); }

    private void startMonitor() {
        if (udfps == null || !udfps.isRunning()) {
            if (udfps != null) udfps.stop();
            final UdfpsSensorMonitor[] h = new UdfpsSensorMonitor[1];
            h[0] = new UdfpsSensorMonitor(event -> uiHandler.post(() -> {
                if (udfps == h[0]) onUdfpsEvent(event);
            }));
            udfps = h[0];
            udfps.start();
        }
        udfpsRunning = true;

        if (PrefsHelper.triggerMode(PrefsHelper.getPrefs(this)) != PrefsHelper.TRIGGER_HYBRID) {
            if (monitor != null) monitor.stop();
            monitor = null;
            monitorRunning = false;
            return;
        }
        if (monitor != null && monitor.isRunning()) {
            monitorRunning = true;
            return;
        }
        if (monitor != null) monitor.stop();
        final RootTouchMonitor[] holder = new RootTouchMonitor[1];
        holder[0] = new RootTouchMonitor(this, wm, (x, y) -> {
            if (monitor == holder[0]) onRootTouchDown(x, y);
        });
        monitor = holder[0];
        monitor.start();
        monitorRunning = true;
    }

    private void stopUdfps() {
        UdfpsSensorMonitor old = udfps;
        udfps = null;
        udfpsRunning = false;
        if (old != null) old.stop();
    }

    private void stopTouchMonitor() {
        RootTouchMonitor old = monitor;
        monitor = null;
        monitorRunning = false;
        if (old != null) old.stop();
    }

    private void stopMonitor() {
        uiHandler.removeCallbacks(endUnlockGrace);
        awaitingLateAuth = false;
        stopTouchMonitor();
        stopUdfps();
    }

    private void restartMonitor() {
        stopMonitor();
        startMonitor();
    }

    private void syncMonitor(boolean force) {
        if (isLocked() || !isScreenOn()) {
            if (force) restartMonitor(); else startMonitor();
        } else if (!awaitingLateAuth || force) {
            stopMonitor();
        }
    }

    private void restartMonitorIfNeeded() {
        stopMonitor();
        syncMonitor(false);
    }

    private void onUdfpsEvent(UdfpsSensorMonitor.Event event) {
        // Finger-up and failed attempts must not interrupt an animation already playing.
        if (event != UdfpsSensorMonitor.Event.FINGER_DOWN
            && event != UdfpsSensorMonitor.Event.AUTH_SUCCEEDED) return;

        long now = SystemClock.uptimeMillis();
        if (!isLocked()) {
            if (event == UdfpsSensorMonitor.Event.AUTH_SUCCEEDED && awaitingLateAuth
                && now - unlockedAtMs <= 1_000L) {
                awaitingLateAuth = false;
                uiHandler.removeCallbacks(endUnlockGrace);
                stopUdfps();
                blockedByNonFp = false;
                scannerTouched = true;
                lastTouchMs = now;
                if (!(isAttached && dropView != null && dropView.isRunning())) {
                    playAnimation(false);
                }
            }
            return;
        }

        blockedByNonFp = false;
        scannerTouched = true;
        lastTouchMs = now;
        if (isScreenOn()) onLockscreenTouch();
    }

    private void onRootTouchDown(float x, float y) {
        SharedPreferences sp = PrefsHelper.getPrefs(this);
        int cx = sp.getInt("pos_x", 540);
        int cy = sp.getInt("pos_y", 1750);
        if (PrefsHelper.triggerMode(sp) != PrefsHelper.TRIGGER_HYBRID) return;
        float radius = PrefsHelper.computeScannerHitRadiusPx(getResources().getDisplayMetrics().density);
        if (Math.hypot(x - cx, y - cy) > radius) return;
        uiHandler.post(() -> {
            if (PrefsHelper.triggerMode(PrefsHelper.getPrefs(this)) != PrefsHelper.TRIGGER_HYBRID) return;
            if (!isLocked()) return;
            blockedByNonFp = false;
            scannerTouched = true;
            lastTouchMs = SystemClock.uptimeMillis();
            if (isScreenOn()) onLockscreenTouch();
        });
    }

    private void onLockscreenTouch() {
        long now = SystemClock.uptimeMillis();
        if (!isScreenOn() || !isLocked() || blockedByNonFp) return;
        if (animActive && isAttached && dropView != null && dropView.isRunning()) return;
        if (lastAnimMs > 0L && (now - lastAnimMs) < TOUCH_COOLDOWN_MS) return;
        uiHandler.removeCallbacks(lockscreenTimeoutRunnable);
        uiHandler.postDelayed(lockscreenTimeoutRunnable, 1_800L);
        playAnimation(true);
    }

    private void onUnlocked() {
        if (unlockHandled) return;
        unlockHandled = true;
        prevLocked = false;
        unlockedAtMs = SystemClock.uptimeMillis();
        boolean haveFingerprint = scannerTouched || (animActive && isAttached);
        if (!haveFingerprint && udfps != null && udfps.isRunning()) {
            // The success log can arrive slightly after the keyguard disappears.
            stopTouchMonitor();
            awaitingLateAuth = true;
            uiHandler.removeCallbacks(endUnlockGrace);
            uiHandler.postDelayed(endUnlockGrace, 800L);
        } else {
            stopMonitor();
        }
        uiHandler.removeCallbacks(lockscreenTimeoutRunnable);

        long now = SystemClock.uptimeMillis();
        boolean recent = scannerTouched || (lastTouchMs > 0L && (now - lastTouchMs) <= 3_000L);
        if (blockedByNonFp && !recent && !(animActive && isAttached)) {
            destroyOverlay("unlock-blocked");
            return;
        }
        blockedByNonFp = false;
        if (isAttached && dropView != null && dropView.isRunning()) {
            dropView.onUnlockTransition();
            return;
        }
        if (recent && !animActive) {
            playAnimation(false);
            return;
        }
        destroyOverlay("unlock-no-recent-touch");
    }

    private boolean hasRecentScannerTouch() {
        return animActive || scannerTouched
            || (lastTouchMs > 0L && (SystemClock.uptimeMillis() - lastTouchMs) <= 2_500L);
    }

    static boolean isFailedFingerprintMessage(String cls, String desc, String txt) {
        String all = ((cls == null ? "" : cls) + " " + (desc == null ? "" : desc) + " "
            + (txt == null ? "" : txt)).toLowerCase(Locale.ROOT);
        return all.contains("not recognized") || all.contains("try again") || all.contains("too fast")
            || all.contains("не распознан") || all.contains("попробуйте") || all.contains("приложите")
            || all.contains("fingerprint") || all.contains("udfps") || all.contains("отпечат");
    }

    static boolean isCredentialClick(String clsRaw, String descRaw) {
        String cls = clsRaw == null ? "" : clsRaw.toLowerCase(Locale.ROOT);
        String desc = descRaw == null ? "" : descRaw.toLowerCase(Locale.ROOT);
        if (cls.contains("fingerprint") || cls.contains("udfps") || cls.contains("biometric")
            || desc.contains("fingerprint") || desc.contains("отпечат") || desc.contains("biometric")) {
            return false;
        }
        return cls.contains("pin_button") || cls.contains("numpad") || cls.contains("lockpattern")
            || cls.contains("password") || cls.contains("pinview") || cls.contains("pinkey")
            || cls.contains("key_enter") || cls.contains("key_delete")
            || desc.contains("digit") || desc.contains("delete") || desc.contains("стереть")
            || desc.contains("password") || desc.contains("пароль");
    }

    private void detectNonFingerprintEvent(AccessibilityEvent event) {
        if (hasRecentScannerTouch()) return;
        String pkg = event.getPackageName() == null ? "" : event.getPackageName().toString().toLowerCase(Locale.ROOT);
        int type = event.getEventType();
        String cls = event.getClassName() == null ? "" : event.getClassName().toString().toLowerCase(Locale.ROOT);
        String desc = event.getContentDescription() == null ? "" : event.getContentDescription().toString().toLowerCase(Locale.ROOT);
        StringBuilder sb = new StringBuilder();
        if (event.getText() != null) {
            for (CharSequence cs : event.getText()) if (cs != null) sb.append(cs).append(' ');
        }
        if (isFailedFingerprintMessage(cls, desc, sb.toString())) return;

        boolean camera = pkg.contains("camera") && type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
        boolean textInput = type == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED
            && (event.isPassword() || cls.contains("edittext") || cls.contains("password") || cls.contains("pinview"));
        boolean keyClick = type == AccessibilityEvent.TYPE_VIEW_CLICKED && isCredentialClick(cls, desc);
        if (camera || textInput || keyClick) {
            blockedByNonFp = true;
            Log.i(TAG, "blocked by non-fingerprint input: type=" + type + " pkg=" + pkg + " cls=" + cls);
        }
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || wm == null) return;
        boolean lockedNow = isLocked();
        if (lockedNow) {
            if (!prevLocked) {
                unlockHandled = false;
                blockedByNonFp = false;
                awaitingLateAuth = false;
                uiHandler.removeCallbacks(endUnlockGrace);
            }
            startMonitor();
            if (isScreenOn()) detectNonFingerprintEvent(event);
        } else if (prevLocked && !unlockHandled) {
            onUnlocked();
            return;
        }
        prevLocked = lockedNow;
    }

    private void playAnimation(boolean requireLocked) {
        if ((requireLocked && (!isScreenOn() || !isLocked())) || blockedByNonFp) return;
        lastAnimMs = SystemClock.uptimeMillis();
        final long gen = ++animGen;
        animActive = true;

        if (isAttached && dropView != null) {
            dropView.triggerDrop(() -> onAnimationDone(gen));
            return;
        }

        SharedPreferences prefs = PrefsHelper.getPrefs(this);
        int scannerType = prefs.getInt("scanner_type", SCANNER_OPTICAL);
        int speedPct = Math.max(50, Math.min(200, prefs.getInt("anim_speed_pct", 100)));
        float baseSpeed = speedPct / 100f;
        float speed = scannerType == SCANNER_OPTICAL
            ? Math.max(0.5f, baseSpeed * 0.92f)
            : Math.min(2.5f, baseSpeed * 1.15f);

        int cx = prefs.getInt("pos_x", 540);
        int cy = prefs.getInt("pos_y", 1750);
        int effectSize = PrefsHelper.effectSize(prefs);
        int mode = prefs.getInt("anim_mode", LiquidDropView.MODE_EMOJI);

        int[] screen = WallpaperExtractor.screenSize(this);
        int screenW = screen[0], screenH = screen[1];
        boolean fullscreen = mode == LiquidDropView.MODE_FULLSCREEN;
        int boxW = fullscreen ? screenW : Math.round(effectSize * 3.7f);
        int boxH = fullscreen ? screenH : Math.round(effectSize * 3.7f);
        int left = fullscreen ? 0 : cx - boxW / 2;
        int top = fullscreen ? 0 : cy - boxH / 2;

        dropView = new LiquidDropView(this);
        dropView.setPreviewMode(false);
        dropView.setAnimMode(mode);
        dropView.setEmojiTrail(prefs.getInt("emoji_trail", LiquidDropView.EMOJI_TRAIL_FAN));
        dropView.setEmojiBurstSet(prefs.getString("emoji_burst_set", LiquidDropView.DEFAULT_EMOJI_SET));
        dropView.setAnimSpeedMultiplier(speed);
        dropView.setGeometry(fullscreen ? cx : boxW / 2f, fullscreen ? cy : boxH / 2f, effectSize);
        if (wallpaperCache != null && !wallpaperCache.isRecycled()) {
            dropView.setBackground(wallpaperCache, screenW, screenH, left, top);
        }

        dropParams = new WindowManager.LayoutParams(
            boxW, boxH,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT);
        dropParams.gravity = Gravity.TOP | Gravity.START;
        dropParams.x = left;
        dropParams.y = top;
        dropParams.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;

        try {
            wm.addView(dropView, dropParams);
            isAttached = true;
            dropView.triggerDrop(() -> onAnimationDone(gen));
        } catch (Throwable t) {
            animActive = false;
            dropView = null;
            dropParams = null;
            isAttached = false;
            Log.w(TAG, "playAnimation: addView failed", t);
        }
    }

    private void onAnimationDone(long gen) {
        uiHandler.post(() -> {
            if (gen == animGen) destroyOverlay("animation-done");
        });
    }

    private void destroyOverlay(String reason) {
        if (dropView != null || animActive) Log.i(TAG, "destroyOverlay: " + reason);
        animGen++;
        animActive = false;
        uiHandler.removeCallbacks(lockscreenTimeoutRunnable);
        if (dropView != null) {
            dropView.setAlpha(0f);
            dropView.setVisibility(View.GONE);
            if (isAttached) {
                try { wm.removeViewImmediate(dropView); } catch (Throwable ignored) {}
            }
            dropView = null;
            dropParams = null;
            isAttached = false;
        }
    }

    private void applyWallpaper(Bitmap ready) {
        uiHandler.post(() -> {
            Bitmap old = wallpaperCache;
            wallpaperCache = ready;
            refreshWallpaperOnView();
            if (old != null && old != ready && !old.isRecycled()) old.recycle();
        });
    }

    private void loadWallpaperFromDisk() {
        if (!PrefsHelper.isUserUnlocked(this) || bgPool.isShutdown()) return;
        bgPool.execute(() -> {
            try {
                File f = new File(getFilesDir(), WallpaperExtractor.SOURCE_FILE);
                if (!f.exists()) return;
                int[] sz = WallpaperExtractor.screenSize(this);
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(f.getAbsolutePath(), o);
                if (o.outWidth <= 0 || o.outHeight <= 0) return;
                o.inSampleSize = WallpaperExtractor.sampleSize(o.outWidth, o.outHeight, sz[0], sz[1]);
                o.inJustDecodeBounds = false;
                Bitmap decoded = BitmapFactory.decodeFile(f.getAbsolutePath(), o);
                if (decoded == null) return;
                Bitmap cropped = WallpaperExtractor.centerCrop(decoded, sz[0], sz[1]);
                if (cropped != decoded) decoded.recycle();
                applyWallpaper(cropped);
            } catch (Throwable t) {
                Log.i(TAG, "load wallpaper failed: " + t);
            }
        });
    }

    private void syncWallpaper() {
        if (!PrefsHelper.isUserUnlocked(this) || bgPool.isShutdown()) return;
        if (WallpaperExtractor.hasCustomWallpaper(this)) {
            loadWallpaperFromDisk();
            return;
        }
        bgPool.execute(() -> {
            try {
                Bitmap ready = WallpaperExtractor.extractAndSave(this);
                if (ready != null) applyWallpaper(ready);
            } catch (Throwable t) {
                Log.i(TAG, "syncWallpaper failed: " + t);
            }
        });
    }

    private void refreshWallpaperOnView() {
        if (isAttached && dropView != null && dropParams != null && wallpaperCache != null && !wallpaperCache.isRecycled()) {
            int[] sz = WallpaperExtractor.screenSize(this);
            dropView.setBackground(wallpaperCache, sz[0], sz[1], dropParams.x, dropParams.y);
            dropView.invalidate();
        }
    }

    @Override public void onInterrupt() {
        destroyOverlay("interrupt");
    }

    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        refreshWallpaperOnView();
    }

    @Override public boolean onUnbind(Intent intent) {
        connected = false;
        stopMonitor();
        destroyOverlay("unbind");
        return super.onUnbind(intent);
    }

    @Override public void onDestroy() {
        connected = false;
        stopMonitor();
        destroyOverlay("service-destroy");
        uiHandler.removeCallbacksAndMessages(null);
        bgPool.shutdown();
        if (receiverRegistered) {
            try { unregisterReceiver(receiver); } catch (Throwable ignored) {}
            try { unregisterReceiver(commandReceiver); } catch (Throwable ignored) {}
            receiverRegistered = false;
        }
        super.onDestroy();
    }
}
