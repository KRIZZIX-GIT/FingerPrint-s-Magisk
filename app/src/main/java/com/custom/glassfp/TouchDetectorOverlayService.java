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
    private static final long TOUCH_COOLDOWN_MS = AnimationInstances.DEBOUNCE_MS;

    private static volatile boolean connected = false;
    private static volatile boolean monitorRunning = false;
    private static volatile boolean udfpsRunning = false;

    public static boolean isUdfpsRunning() { return udfpsRunning; }

    public static boolean isConnected() { return connected; }
    public static boolean isMonitorRunning() { return monitorRunning; }

    private LiquidDropView iconOverlayView;
    private android.hardware.display.DisplayManager displayManager;
    private boolean iconSuppressed = false;
    private long iconSuppressedAt = 0L;
    private boolean iconSuccessHidden = false;
    private final IconVisibilityController iconCtl =
        new IconVisibilityController(IconVisibilityController.MAGISK_FALLBACK_MS);
    private boolean bouncerShown = false;
    private long lastBouncerScanMs = 0L;
    private long deferHeavyA11yUntilMs = 0L;
    private final UnlockSourceTracker unlockSrc = new UnlockSourceTracker();
    /** One press = one animation: every trigger source goes through this gate. */
    private final TriggerGate triggerGate = new TriggerGate();

    private void logGate(String source, boolean start) {
        Log.i(TriggerGate.TAG, "magisk " + source + " decision=" + (start ? "START" : "CONTINUE")
            + " | " + triggerGate.lastDecision() + " running=" + (dropView != null && dropView.isRunning()));
    }
    private final Runnable iconVisibilityTick = new Runnable() {
        @Override public void run() { applyIconVisibility(); }
    };

    private void scheduleIconVisibilityTick() {
        uiHandler.removeCallbacks(iconVisibilityTick);
        long d = iconCtl.nextCheckDelay(SystemClock.uptimeMillis());
        if (d >= 0L) uiHandler.postDelayed(iconVisibilityTick, Math.max(16L, d + 5L));
    }

    private void applyIconVisibility() {
        long now = SystemClock.uptimeMillis();
        iconCtl.onKeyguardLocked(isLocked(), now);
        boolean visible = iconCtl.isVisible(now) && !iconSuccessHidden;
        iconSuppressed = !visible;
        if (visible && isLocked() && isInteractiveDisplay() && !blockedByNonFp) {
            syncIconOverlay();
        } else if (!visible && iconOverlayView != null && iconOverlayView.getVisibility() == View.VISIBLE) {
            iconOverlayView.animate().cancel();
            iconOverlayView.setAlpha(0f);
            iconOverlayView.setVisibility(View.INVISIBLE);
        }
        scheduleIconVisibilityTick();
    }

    private boolean scanBouncerTree(android.view.accessibility.AccessibilityNodeInfo node, int depth, int[] budget) {
        if (node == null || depth > 14 || budget[0]-- <= 0) return false;
        try {
            String id = node.getViewIdResourceName();
            String cls = node.getClassName() == null ? null : node.getClassName().toString();
            String txt = node.getText() == null ? null : node.getText().toString();
            String desc = node.getContentDescription() == null ? null : node.getContentDescription().toString();
            if (node.isVisibleToUser() && BouncerDetector.matchesBouncer(id, cls, txt, desc)) return true;
            int n = node.getChildCount();
            for (int i = 0; i < n; i++) {
                android.view.accessibility.AccessibilityNodeInfo ch = node.getChild(i);
                if (ch == null) continue;
                boolean found = scanBouncerTree(ch, depth + 1, budget);
                try { ch.recycle(); } catch (Throwable ignored) {}
                if (found) return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private boolean detectBouncerInWindows() {
        int[] budget = new int[]{400};
        try {
            java.util.List<android.view.accessibility.AccessibilityWindowInfo> wins = getWindows();
            if (wins != null && wins.size() > 0) {
                for (android.view.accessibility.AccessibilityWindowInfo w : wins) {
                    if (w == null) continue;
                    android.view.accessibility.AccessibilityNodeInfo root = w.getRoot();
                    if (root == null) continue;
                    CharSequence pkg = root.getPackageName();
                    boolean sys = BouncerDetector.isSystemUiPackage(pkg == null ? "" : pkg.toString());
                    boolean found = sys && scanBouncerTree(root, 0, budget);
                    try { root.recycle(); } catch (Throwable ignored) {}
                    if (found) return true;
                }
                return false;
            }
        } catch (Throwable ignored) {}
        try {
            return scanBouncerTree(getRootInActiveWindow(), 0, budget);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void updateBouncerState(AccessibilityEvent event) {
        int type = event.getEventType();
        if (type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            && type != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
            && type != AccessibilityEvent.TYPE_WINDOWS_CHANGED) return;
        String pkg = event.getPackageName() == null ? "" : event.getPackageName().toString();
        if (!BouncerDetector.isSystemUiPackage(pkg)) return;
        if (!isLocked()) { setBouncerShown(false); return; }
        long now = SystemClock.uptimeMillis();
        String cls = event.getClassName() == null ? null : event.getClassName().toString();
        String desc = event.getContentDescription() == null ? null : event.getContentDescription().toString();
        StringBuilder sb = new StringBuilder();
        if (event.getText() != null) for (CharSequence cs : event.getText()) if (cs != null) sb.append(cs).append(' ');
        if (BouncerDetector.matchesBouncer(null, cls, sb.toString(), desc)) {
            setBouncerShown(true);
            lastBouncerScanMs = now;
            return;
        }
        if (now < deferHeavyA11yUntilMs || now - lastBouncerScanMs < 250L) return;
        lastBouncerScanMs = now;
        setBouncerShown(detectBouncerInWindows());
    }

    private void setBouncerShown(boolean shown) {
        if (shown == bouncerShown) return;
        bouncerShown = shown;
        Log.i(TAG, "bouncer " + (shown ? "shown" : "hidden"));
        iconCtl.onBouncerShown(shown, SystemClock.uptimeMillis());
        if (shown) unlockSrc.onBouncerShown(SystemClock.uptimeMillis());
        applyIconVisibility();
    }
    private SharedPreferences observedPrefs;
    private String iconConfigSignature = "";

    private final Runnable restoreIconRunnable = () -> {
        if (!isLocked()) return;
        if (bouncerShown) { applyIconVisibility(); return; }
        iconSuppressed = false;
        if (!isInteractiveDisplay()) keepIconWhileScreenOff(); else syncIconOverlay();
        TouchDetectorOverlayService.this.uiHandler.removeCallbacks(TouchDetectorOverlayService.this.iconWatchdog);
        TouchDetectorOverlayService.this.uiHandler.postDelayed(TouchDetectorOverlayService.this.iconWatchdog, 250L);
    };

    private final Runnable iconWatchdog = new Runnable() {
        @Override public void run() {
            if (!connected) return;
            if (iconSuppressed && !iconSuccessHidden
                && SystemClock.uptimeMillis() - iconSuppressedAt >= 600L && !bouncerShown) {
                // Recover if the device did not report a release or failure event.
                iconSuppressed = false;
            }
            if (iconSuccessHidden && isLocked()
                && SystemClock.uptimeMillis() - iconSuppressedAt >= 2_500L) {
                iconSuccessHidden = false;
                iconSuppressed = false;
            }
            if (iconOverlayView != null && !iconOverlayView.isAttachedToWindow()) {
                removeIconOverlay();
            }
            if (!isInteractiveDisplay() && isLocked() && !blockedByNonFp && isCustomIconEnabled()) {
                keepIconWhileScreenOff();
            } else {
                syncIconOverlay();
            }
            uiHandler.postDelayed(this, 1_000L);
        }
    };

    private final android.hardware.display.DisplayManager.DisplayListener displayListener =
        new android.hardware.display.DisplayManager.DisplayListener() {
            @Override public void onDisplayAdded(int displayId) {}
            @Override public void onDisplayRemoved(int displayId) {}
            @Override public void onDisplayChanged(int displayId) {
                if (displayId != android.view.Display.DEFAULT_DISPLAY) return;
                if (!isInteractiveDisplay()) {
                    // Screen off / AOD transition: keep the custom icon attached and fully visible
                    // while locked so it is already on screen when the panel wakes.
                    if (isLocked() && !blockedByNonFp && isCustomIconEnabled()) {
                        keepIconWhileScreenOff();
                    } else {
                        removeIconOverlay();
                    }
                } else {
                    if (!isLocked() && prevLocked && !unlockHandled) {
                        onUnlocked();
                    } else {
                        syncMonitor(false);
                        if (isLocked()) {
                            deferHeavyA11yUntilMs = SystemClock.uptimeMillis() + 300L;
                            prepareStandbyOverlay(false);
                            preShowIconOnWake();
                        } else {
                            syncIconOverlay();
                        }
                    }
                }
            }
        };

    private volatile int cachedPosX = 540;
    private volatile int cachedPosY = 1750;
    private volatile int cachedTriggerMode = PrefsHelper.DEFAULT_TRIGGER_MODE;
    private volatile boolean cachedCustomIconEnabled = false;
    private volatile float cachedDensity = 2.625f;
    private volatile boolean animConfigDirty = true;

    private void refreshHotPrefsCache() {
        try {
            SharedPreferences sp = PrefsHelper.getPrefs(this);
            cachedPosX = sp.getInt("pos_x", 540);
            cachedPosY = sp.getInt("pos_y", 1750);
            cachedTriggerMode = PrefsHelper.triggerMode(sp);
            cachedCustomIconEnabled = sp.getInt("icon_type", LiquidDropView.ICON_NONE) != LiquidDropView.ICON_NONE;
            cachedDensity = getResources().getDisplayMetrics().density;
            animConfigDirty = true;
        } catch (Throwable ignored) {}
    }

    private final SharedPreferences.OnSharedPreferenceChangeListener iconPrefsListener = (sp, key) -> {
        refreshHotPrefsCache();
        if (key == null || key.startsWith("icon_") || key.equals("custom_symbol")
            || key.equals("pos_x") || key.equals("pos_y")) {
            TouchDetectorOverlayService.this.uiHandler.post(() -> {
                if (!connected) return;
                String signature = currentIconSignature();
                if (!signature.equals(iconConfigSignature)) {
                    iconConfigSignature = signature;
                    removeIconOverlay();
                    syncMonitor(false);
                    syncIconOverlay();
                }
            });
        }
    };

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
        if (awaitingLateAuth && !isLocked()) {
            // No fingerprint success arrived after the keyguard went away: not a fingerprint unlock.
            hideOverlayForReuse("late-auth-timeout");
            unlockSrc.reset();
        }
        awaitingLateAuth = false;
        updateReaderAcceptance();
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

    private final Handler uiHandler = Handler.createAsync(Looper.getMainLooper());
    private final ExecutorService bgPool = Executors.newSingleThreadExecutor();

    private long lastAnimEndUptimeMs = 0L;
    private boolean wallpaperRefreshPending = false;
    private boolean wallpaperRefreshForce = false;

    private final Runnable deferredWallpaperSync = () -> {
        if (!connected || !wallpaperRefreshPending) return;
        long sinceEnd = lastAnimEndUptimeMs > 0L
            ? Math.max(0L, SystemClock.uptimeMillis() - lastAnimEndUptimeMs)
            : WallpaperRefreshPolicy.IDLE_DEFER_MS;
        if (!WallpaperRefreshPolicy.shouldExtractNow(animActive, isLocked() && isScreenOn(), sinceEnd)) {
            uiHandler.postDelayed(this.deferredWallpaperSync, WallpaperRefreshPolicy.IDLE_DEFER_MS);
            return;
        }
        boolean force = wallpaperRefreshForce;
        wallpaperRefreshPending = false;
        wallpaperRefreshForce = false;
        runWallpaperExtractNow(force);
    };

    private void requestWallpaperRefresh(boolean force) {
        wallpaperRefreshPending = true;
        wallpaperRefreshForce |= force;
        uiHandler.removeCallbacks(deferredWallpaperSync);
        long sinceEnd = lastAnimEndUptimeMs > 0L
            ? Math.max(0L, SystemClock.uptimeMillis() - lastAnimEndUptimeMs)
            : WallpaperRefreshPolicy.IDLE_DEFER_MS;
        long delay = WallpaperRefreshPolicy.shouldExtractNow(animActive, isLocked() && isScreenOn(), sinceEnd)
            ? 0L
            : WallpaperRefreshPolicy.IDLE_DEFER_MS;
        uiHandler.postDelayed(deferredWallpaperSync, delay);
    }

    private final Runnable deferredUnlockCleanup = () -> {
        if (isLocked()) return;
        removeIconOverlay();
        updateReaderAcceptance();
    };

    private final Runnable lockscreenTimeoutRunnable = new Runnable() {
        @Override public void run() {
            if (!isLocked()) return;
            long elapsed = SystemClock.uptimeMillis() - lastAnimMs;
            if (dropView != null && dropView.isRunning() && elapsed < 3_500L) {
                uiHandler.postDelayed(this, 400L);
                return;
            }
            if (isAttached && dropView != null) {
                animActive = false;
                dropView.resetStandby();
            }
        }
    };

    // Wallpaper extraction is strictly event-driven (ACTION_WALLPAPER_CHANGED / explicit refresh)
    // and deferred until idle via WallpaperRefreshPolicy — never polled or triggered on screen-on.

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (intent == null || intent.getAction() == null) return;
            switch (intent.getAction()) {
                case Intent.ACTION_WALLPAPER_CHANGED:
                    requestWallpaperRefresh(false);
                    break;
                case ACTION_REFRESH_WALLPAPER:
                    requestWallpaperRefresh(true);
                    break;
                case ACTION_RELOAD_MONITOR:
                    Log.i(TAG, "reload requested");
                    syncMonitor(false);
                    loadWallpaperFromDisk();
                    break;
                case Intent.ACTION_SCREEN_ON: {
                    long now = SystemClock.uptimeMillis();
                    deferHeavyA11yUntilMs = now + 350L;
                    boolean recent = scannerTouched && lastTouchMs > 0L && (now - lastTouchMs) <= 1_500L;
                    long touchTime = lastTouchMs;
                    if (!isLocked() && prevLocked && !unlockHandled && !blockedByNonFp) {
                        onUnlocked();
                        break;
                    }
                    if (unlockHandled && !isLocked()) {
                        syncMonitor(false);
                        break;
                    }
                    if (isLocked() && animActive && isAttached && dropView != null && dropView.isRunning()) {
                        // Preserve an animation that already started during the screen wake-up.
                        syncMonitor(false);
                        break;
                    }
                    if (!isLocked()) {
                        hideOverlayForReuse("screen-on-unlocked");
                    } else if (isAttached && dropView != null) {
                        animActive = false;
                        dropView.setVisibility(View.INVISIBLE);
                    }
                    resetState(isLocked());
                    syncMonitor(false);
                    if (isLocked()) {
                        prepareStandbyOverlay(false);
                    }
                    if (prevLocked && recent) {
                        scannerTouched = true;
                        lastTouchMs = touchTime;
                        onLockscreenTouch("screen-on-replay", false, System.nanoTime());
                    }
                    break;
                }
                case Intent.ACTION_SCREEN_OFF:
                    uiHandler.removeCallbacks(deferredWallpaperSync);
                    uiHandler.removeCallbacks(deferredUnlockCleanup);
                    triggerGate.reset();
                    keepIconWhileScreenOff();
                    iconSuppressed = false;
                    iconSuccessHidden = false;
                    uiHandler.removeCallbacks(restoreIconRunnable);
                    resetState(true);
                    // Keep standby overlay attached (INVISIBLE) and pre-warmed across screen-off
                    // while locked so an immediate touch right after wake has zero addView/shader stall.
                    if (isAttached && dropView != null) {
                        dropView.resetStandby();
                    } else {
                        prepareStandbyOverlay(true);
                    }
                    // Keep existing root touch + UDFPS readers alive across screen-off instead of
                    // killing and respawning su processes on every screen off.
                    startMonitor();
                    break;
                case Intent.ACTION_USER_PRESENT:
                    onUnlocked();
                    break;
                case Intent.ACTION_USER_UNLOCKED:
                    PrefsHelper.mirror(TouchDetectorOverlayService.this);
                    registerIconPrefsListener();
                    removeIconOverlay();
                    loadWallpaperFromDisk();
                    if (!new File(getFilesDir(), WallpaperExtractor.SOURCE_FILE).exists()) {
                        requestWallpaperRefresh(false);
                    }
                    syncMonitor(false);
                    break;
            }
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                keepIconWhileScreenOff();
            } else if (Intent.ACTION_SCREEN_ON.equals(intent.getAction()) && isLocked()) {
                preShowIconOnWake();
            } else {
                syncIconOverlay();
            }
        }
    };

    private void keepIconWhileScreenOff() {
        if (wm == null || !connected || !isLocked() || blockedByNonFp || !isCustomIconEnabled()) return;
        iconCtl.onScreenOffWhileLocked(SystemClock.uptimeMillis());
        iconSuppressed = false;
        iconSuccessHidden = false;
        if (iconOverlayView == null || !iconOverlayView.isAttachedToWindow()) {
            if (iconOverlayView != null) removeIconOverlay();
            mountIconOverlayScreenOffOk();
        }
        if (iconOverlayView != null) {
            iconOverlayView.animate().cancel();
            iconOverlayView.resetIdleIcon();
            iconOverlayView.setAlpha(1f);
            iconOverlayView.setVisibility(View.VISIBLE);
            iconOverlayView.prepareForWake();
        }
    }

    private void preShowIconOnWake() {
        if (wm == null || !connected || !isLocked() || blockedByNonFp || !isCustomIconEnabled()) return;
        if (bouncerShown) { applyIconVisibility(); return; }
        // Whatever hid the icon before the screen went off (finger down, failed attempt) is over:
        // start the wake with the icon visible.
        iconCtl.onScreenOffWhileLocked(SystemClock.uptimeMillis());
        iconSuppressed = false;
        iconSuccessHidden = false;
        if (iconOverlayView == null || !iconOverlayView.isAttachedToWindow()) {
            if (iconOverlayView != null) removeIconOverlay();
            syncIconOverlay();
        }
        if (iconOverlayView != null && !iconSuppressed) {
            iconOverlayView.animate().cancel();
            iconOverlayView.resetIdleIcon();
            iconOverlayView.setVisibility(View.VISIBLE);
            iconOverlayView.setAlpha(1f);
            iconOverlayView.prepareForWake();
        }
    }

    private boolean allowIconWhileScreenOff = false;

    private void mountIconOverlayScreenOffOk() {
        allowIconWhileScreenOff = true;
        try {
            syncIconOverlay();
        } finally {
            allowIconWhileScreenOff = false;
        }
    }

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
        // No periodic wallpaper polling; load cached wallpaper from disk once on connect.

        displayManager = (android.hardware.display.DisplayManager) getSystemService(DISPLAY_SERVICE);
        if (displayManager != null) {
            displayManager.unregisterDisplayListener(displayListener);
            displayManager.registerDisplayListener(displayListener, uiHandler);
        }
        registerIconPrefsListener();
        uiHandler.removeCallbacks(iconWatchdog);
        uiHandler.postDelayed(iconWatchdog, 1_000L);

        DeviceCompatProfile.detect().log();
        PrefsHelper.mirror(this);
        loadWallpaperFromDisk();
        if (!new File(getFilesDir(), WallpaperExtractor.SOURCE_FILE).exists()) {
            requestWallpaperRefresh(false);
        }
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
            h[0] = new UdfpsSensorMonitor(event -> {
                final long eventNs = System.nanoTime();
                Runnable r = () -> {
                    if (udfps == h[0]) onUdfpsEvent(event, eventNs);
                };
                if (event == UdfpsSensorMonitor.Event.FINGER_DOWN || event == UdfpsSensorMonitor.Event.AUTH_SUCCEEDED) {
                    uiHandler.postAtFrontOfQueue(r);
                } else {
                    uiHandler.post(r);
                }
            });
            udfps = h[0];
            udfps.setAccepting(PersistentReaderPolicy.acceptUdfps(isLocked(), awaitingLateAuth));
            udfps.start();
        }
        udfpsRunning = true;

        boolean hybrid = cachedTriggerMode == PrefsHelper.TRIGGER_HYBRID;
        // Raw touch data arrives before most fingerprint logs. When an icon is enabled,
        // use it to hide the icon even if animations themselves are triggered only by UDFPS.
        // The raw reader stays alive in every mode (started once); mode only gates delivery,
        // so switching modes never starts a new su session.
        if (monitor != null && monitor.isRunning()) {
            monitorRunning = hybrid;
            updateReaderAcceptance();
            return;
        }
        if (monitor != null) monitor.stop();
        final RootTouchMonitor[] holder = new RootTouchMonitor[1];
        holder[0] = new RootTouchMonitor(this, wm, new RootTouchMonitor.TouchListener() {
            @Override public void onTouchDown(float x, float y) {
                if (monitor == holder[0]) onRootTouchDown(x, y);
            }
            @Override public void onTouchUp() {
                uiHandler.post(() -> {
                    if (monitor != holder[0]) return;
                    triggerGate.onFingerUp("raw-touch-up", SystemClock.uptimeMillis());
                    if (iconSuppressed && !iconSuccessHidden) {
                        scheduleIconRestore();
                    }
                });
            }
        });
        monitor = holder[0];
        monitor.setAccepting(PersistentReaderPolicy.acceptRawTouch(isLocked()));
        monitor.start();
        monitorRunning = hybrid;
        updateReaderAcceptance();
    }

    /**
     * v3.3: readers live for the whole service lifetime. Lock state only gates delivery inside
     * the reader threads, so unlock / screen-off / screen-on never spawn or kill su sessions.
     */
    private void updateReaderAcceptance() {
        boolean locked = isLocked();
        if (monitor != null) monitor.setAccepting(PersistentReaderPolicy.acceptRawTouch(locked));
        if (udfps != null) udfps.setAccepting(PersistentReaderPolicy.acceptUdfps(locked, awaitingLateAuth));
    }

    /** Real stop: only when the service is unbound or destroyed. */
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

    private void syncMonitor(boolean force) {
        // Never stop on unlock/screen state changes: ensure the persistent readers run and
        // update whether their events are delivered.
        startMonitor();
        updateReaderAcceptance();
    }

    private void restartMonitorIfNeeded() {
        syncMonitor(false);
    }

    private void onUdfpsEvent(UdfpsSensorMonitor.Event event, long eventNs) {
        if (event == UdfpsSensorMonitor.Event.FINGER_DOWN || event == UdfpsSensorMonitor.Event.AUTH_SUCCEEDED) {
            hideIconImmediately();
            if (event == UdfpsSensorMonitor.Event.AUTH_SUCCEEDED) {
                unlockSrc.onAuthSucceeded(SystemClock.uptimeMillis());
                iconSuccessHidden = true;
                iconCtl.onAuthSucceeded(SystemClock.uptimeMillis());
            }
        } else if (event == UdfpsSensorMonitor.Event.FINGER_UP || event == UdfpsSensorMonitor.Event.AUTH_FAILED) {
            triggerGate.onFingerUp("udfps-" + event, SystemClock.uptimeMillis());
            if (event == UdfpsSensorMonitor.Event.AUTH_FAILED) {
                unlockSrc.onAuthFailed(SystemClock.uptimeMillis());
                iconSuccessHidden = false;
                iconCtl.onAuthFailed(SystemClock.uptimeMillis());
            }
            if (!iconSuccessHidden) scheduleIconRestore();
        }
        // Finger-up and failed attempts must not interrupt an animation already playing.
        if (event != UdfpsSensorMonitor.Event.FINGER_DOWN
            && event != UdfpsSensorMonitor.Event.AUTH_SUCCEEDED) return;

        long now = SystemClock.uptimeMillis();
        if (!isLocked()) {
            if (event == UdfpsSensorMonitor.Event.AUTH_SUCCEEDED && awaitingLateAuth
                && now - unlockedAtMs <= UnlockSourceTracker.MAGISK_SUCCESS_WINDOW_MS) {
                awaitingLateAuth = false;
                uiHandler.removeCallbacks(endUnlockGrace);
                updateReaderAcceptance();
                blockedByNonFp = false;
                scannerTouched = true;
                lastTouchMs = now;
                if (unlockSrc.acceptsLateSuccessMagisk(unlockedAtMs, now)) {
                    unlockSrc.onAuthSucceeded(now);
                    boolean lateRunning = isAttached && dropView != null && dropView.isRunning();
                    boolean lateStart = triggerGate.onUnlockTransition("late-auth-success", now, lateRunning);
                    logGate("late-auth-success", lateStart);
                    if (lateStart && !lateRunning) {
                        playAnimation(false, eventNs, "late-auth-success");
                    }
                } else {
                    Log.i(TAG, "late auth success ignored: unlock came from the bouncer");
                    hideOverlayForReuse("late-auth-after-password");
                }
            }
            return;
        }

        blockedByNonFp = false;
        scannerTouched = true;
        lastTouchMs = now;
        if (event == UdfpsSensorMonitor.Event.FINGER_DOWN) unlockSrc.onScannerTouch(now);
        if (isScreenOn()) {
            if (event == UdfpsSensorMonitor.Event.FINGER_DOWN) onLockscreenTouch("udfps-down", true, eventNs);
            else onLockscreenTouch("udfps-auth-succeeded", false, eventNs);
        }
    }

    private void onRootTouchDown(float x, float y) {
        final long touchNs = System.nanoTime();
        int cx = cachedPosX;
        int cy = cachedPosY;
        if (cachedTriggerMode != PrefsHelper.TRIGGER_HYBRID && !cachedCustomIconEnabled) return;
        float radius = PrefsHelper.computeScannerHitRadiusPx(cachedDensity);
        if (Math.hypot(x - cx, y - cy) > radius) return;
        uiHandler.postAtFrontOfQueue(() -> {
            hideIconImmediately();
            if (cachedTriggerMode != PrefsHelper.TRIGGER_HYBRID) return;
            if (!isLocked()) return;
            blockedByNonFp = false;
            scannerTouched = true;
            lastTouchMs = SystemClock.uptimeMillis();
            unlockSrc.onScannerTouch(lastTouchMs);
            if (isScreenOn()) onLockscreenTouch("raw-touch-down", true, touchNs);
        });
    }

    private void onLockscreenTouch(String source, boolean downEdge, long triggerNs) {
        long now = SystemClock.uptimeMillis();
        if (bouncerShown) {
            Log.i(TriggerGate.TAG, "magisk " + source + " ignored: bouncer shown");
            return;
        }
        if (!isScreenOn() || !isLocked() || blockedByNonFp) {
            Log.i(TriggerGate.TAG, "magisk " + source + " ignored: screenOn=" + isScreenOn()
                + " locked=" + isLocked() + " blockedByNonFp=" + blockedByNonFp);
            return;
        }
        // One press = one animation: raw touch down, UDFPS down/acquired and AUTH_SUCCEEDED of the
        // same press all map to one session; only a new press starts a new instance.
        boolean start = downEdge ? triggerGate.onFingerDown(source, now) : triggerGate.onSignal(source, now);
        logGate(source, start);
        if (!start) {
            if (isAttached && dropView != null) {
                uiHandler.removeCallbacks(lockscreenTimeoutRunnable);
                uiHandler.postDelayed(lockscreenTimeoutRunnable, 1_800L);
            }
            return;
        }
        uiHandler.removeCallbacks(lockscreenTimeoutRunnable);
        uiHandler.postDelayed(lockscreenTimeoutRunnable, 1_800L);
        playAnimation(true, triggerNs, source);
    }

    private void onUnlocked() {
        updateReaderAcceptance();
        // Hide custom icon non-blockingly first; defer synchronous wm.removeViewImmediate() off
        // the unlock animation frames so we don't compound keyguard-dismissal frame hitches.
        if (iconOverlayView != null) {
            iconOverlayView.animate().cancel();
            iconOverlayView.setAlpha(0f);
            iconOverlayView.setVisibility(View.INVISIBLE);
        }
        uiHandler.removeCallbacks(restoreIconRunnable);
        if (unlockHandled) return;
        unlockHandled = true;
        prevLocked = false;
        unlockedAtMs = SystemClock.uptimeMillis();
        boolean haveFingerprint = unlockSrc.isFingerprintUnlockMagisk(unlockedAtMs);
        boolean willAwaitLateAuth = !haveFingerprint && !unlockSrc.isPasswordUnlockIndicated()
            && udfps != null && udfps.isRunning();
        if (willAwaitLateAuth) {
            // The success log can arrive slightly after the keyguard disappears.
            awaitingLateAuth = true;
            updateReaderAcceptance();
            uiHandler.removeCallbacks(endUnlockGrace);
            uiHandler.postDelayed(endUnlockGrace, UnlockSourceTracker.MAGISK_SUCCESS_WINDOW_MS);
        }
        uiHandler.removeCallbacks(lockscreenTimeoutRunnable);

        long now = SystemClock.uptimeMillis();
        boolean fingerprintUnlock = unlockSrc.isFingerprintUnlockMagisk(now);
        Log.i(TAG, "onUnlocked: fingerprintUnlock=" + fingerprintUnlock + " bouncerShown=" + bouncerShown);
        if (!fingerprintUnlock && awaitingLateAuth && !unlockSrc.isPasswordUnlockIndicated()) {
            // Success log may arrive slightly after the keyguard disappears: decide in the late-auth path.
            Log.i(TAG, "onUnlocked: waiting for late fingerprint auth result");
            boolean runningLate = isAttached && dropView != null && dropView.isRunning();
            if (StandbyOverlayPolicy.shouldDestroyOnUnlock(runningLate)) {
                removeIconOverlay();
                hideOverlayForReuse("unlock-awaiting-late-auth");
            }
            return;
        }
        if (!fingerprintUnlock) {
            // PIN / password / pattern unlock (possibly after a failed fingerprint): no animation.
            awaitingLateAuth = false;
            uiHandler.removeCallbacks(endUnlockGrace);
            unlockSrc.reset();
            removeIconOverlay();
            updateReaderAcceptance();
            hideOverlayForReuse("unlock-not-fingerprint");
            return;
        }
        unlockSrc.reset();
        blockedByNonFp = false;
        boolean running = isAttached && dropView != null && dropView.isRunning();
        boolean startNew = triggerGate.onUnlockTransition("unlock-transition", now, running);
        logGate("unlock-transition", startNew);
        if (running) {
            dropView.onUnlockTransition();
            uiHandler.removeCallbacks(deferredUnlockCleanup);
            uiHandler.postDelayed(deferredUnlockCleanup, 1_800L);
            return;
        }
        if (startNew && !animActive) {
            playAnimation(false, System.nanoTime(), "unlock-transition");
            uiHandler.removeCallbacks(deferredUnlockCleanup);
            uiHandler.postDelayed(deferredUnlockCleanup, 1_800L);
            return;
        }
        removeIconOverlay();
        updateReaderAcceptance();
        hideOverlayForReuse("unlock-no-recent-touch");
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

    private void recordCredentialSignal(AccessibilityEvent event) {
        int type = event.getEventType();
        String cls = event.getClassName() == null ? "" : event.getClassName().toString().toLowerCase(Locale.ROOT);
        String desc = event.getContentDescription() == null ? "" : event.getContentDescription().toString().toLowerCase(Locale.ROOT);
        boolean textInput = type == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED
            && (event.isPassword() || cls.contains("edittext") || cls.contains("password") || cls.contains("pinview"));
        boolean keyClick = type == AccessibilityEvent.TYPE_VIEW_CLICKED && isCredentialClick(cls, desc);
        if (textInput || keyClick) unlockSrc.onCredentialInput(SystemClock.uptimeMillis());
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
        recordCredentialSignal(event);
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
        updateBouncerState(event);
        if (!lockedNow && bouncerShown) setBouncerShown(false);
        if (lockedNow) {
            if (!prevLocked) {
                iconCtl.onKeyguardLocked(true, SystemClock.uptimeMillis());
                iconSuppressed = false;
                iconSuccessHidden = false;
                unlockHandled = false;
                blockedByNonFp = false;
                awaitingLateAuth = false;
                uiHandler.removeCallbacks(endUnlockGrace);
            }
            startMonitor();
            if (isScreenOn()) {
                if (!isAttached) prepareStandbyOverlay(false);
                detectNonFingerprintEvent(event);
            }
        } else if (prevLocked && !unlockHandled) {
            onUnlocked();
            return;
        }
        prevLocked = lockedNow;
        if (blockedByNonFp) removeIconOverlay();
        else if (!iconSuppressed && iconOverlayView == null) syncIconOverlay();
    }

    private void applyConfigToDropView(LiquidDropView view) {
        SharedPreferences prefs = PrefsHelper.getPrefs(this);
        int cx = prefs.getInt("pos_x", 540);
        int cy = prefs.getInt("pos_y", 1750);
        int effectSize = PrefsHelper.effectSize(prefs);
        int mode = prefs.getInt("anim_mode", LiquidDropView.MODE_EMOJI);
        int[] screen = WallpaperExtractor.screenSize(this);
        view.setPreviewMode(false);
        view.setAnimMode(mode);
        view.setEmojiTrail(prefs.getInt("emoji_trail", LiquidDropView.EMOJI_TRAIL_FAN));
        view.setEmojiBurstSet(prefs.getString("emoji_burst_set", LiquidDropView.DEFAULT_EMOJI_SET));
        PrefsHelper.applyTiming(this, view);
        view.setSuppressAnimationIcon(true);
        view.setGeometry(cx, cy, effectSize);
        if (wallpaperCache != null && !wallpaperCache.isRecycled()) {
            view.setBackground(wallpaperCache, screen[0], screen[1], 0, 0);
        }
        view.prewarm();
        animConfigDirty = false;
    }

    /**
     * Pre-creates and pre-attaches the animation overlay (INVISIBLE) while locked, with shader and
     * emoji bitmaps pre-warmed, so a scanner touch only flips visibility and starts drawing.
     */
    private void prepareStandbyOverlay(boolean allowScreenOff) {
        if (wm == null) return;
        if (!allowScreenOff && !isScreenOn()) return;
        if (!StandbyOverlayPolicy.canPrepareStandby(connected, allowScreenOff || isLocked(), blockedByNonFp)) return;
        if (isAttached && dropView != null) {
            if (animConfigDirty && !dropView.isRunning()) {
                applyConfigToDropView(dropView);
            }
            return;
        }
        try {
            LiquidDropView view = new LiquidDropView(this);
            applyConfigToDropView(view);
            view.setVisibility(View.INVISIBLE);

            WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                    | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                    | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                    | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT);
            params.gravity = Gravity.TOP | Gravity.START;
            params.x = 0;
            params.y = 0;
            params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;

            wm.addView(view, params);
            dropView = view;
            dropParams = params;
            isAttached = true;
        } catch (Throwable t) {
            dropView = null;
            dropParams = null;
            isAttached = false;
            Log.w(TAG, "prepareStandbyOverlay failed", t);
        }
    }

    private void playAnimation(boolean requireLocked, long triggerNs, String triggerSource) {
        if (requireLocked && bouncerShown) return;
        if ((requireLocked && (!isScreenOn() || !isLocked())) || blockedByNonFp) return;
        lastAnimMs = SystemClock.uptimeMillis();
        final long gen = ++animGen;
        animActive = true;

        if (isAttached && dropView != null) {
            hideIconImmediately();
            if (animConfigDirty && !dropView.isRunning()) {
                applyConfigToDropView(dropView);
            }
            dropView.setAlpha(1f);
            if (dropView.getVisibility() != View.VISIBLE) {
                dropView.setVisibility(View.VISIBLE);
            }
            dropView.recordTriggerForPerf(triggerNs, triggerSource, true);
            dropView.triggerDrop(() -> onAnimationDone(gen));
            return;
        }

        hideIconImmediately();

        dropView = new LiquidDropView(this);
        applyConfigToDropView(dropView);

        dropParams = new WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT);
        dropParams.gravity = Gravity.TOP | Gravity.START;
        dropParams.x = 0;
        dropParams.y = 0;
        dropParams.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;

        try {
            wm.addView(dropView, dropParams);
            isAttached = true;
            dropView.recordTriggerForPerf(triggerNs, triggerSource, false);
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
            if (gen == animGen) {
                lastAnimEndUptimeMs = SystemClock.uptimeMillis();
                if (wallpaperApplyDeferred) {
                    wallpaperApplyDeferred = false;
                    refreshWallpaperOnView();
                }
                boolean lockedNow = isLocked();
                if (!StandbyOverlayPolicy.shouldDestroyOnAnimationDone(lockedNow)) {
                    // Keep the overlay warm in standby for instant re-trigger while locked
                    // (even if the screen turned off).
                    animActive = false;
                    if (dropView != null) {
                        dropView.setVisibility(View.INVISIBLE);
                    }
                    if (isInteractiveDisplay() && !iconSuccessHidden && !iconSuppressed) {
                        syncIconOverlay();
                    }
                } else {
                    uiHandler.removeCallbacks(deferredUnlockCleanup);
                    hideOverlayForReuse("animation-done");
                    removeIconOverlay();
                    updateReaderAcceptance();
                    if (wallpaperRefreshPending) {
                        uiHandler.removeCallbacks(deferredWallpaperSync);
                        uiHandler.postDelayed(deferredWallpaperSync, WallpaperRefreshPolicy.IDLE_DEFER_MS);
                    }
                }
            }
        });
    }

    /**
     * v3.5: after unlock the overlay window stays attached but hidden (INVISIBLE), so the next
     * lock/wake does not pay addView + first-draw shader setup again. The window is removed only
     * when the service itself goes away.
     */
    private void hideOverlayForReuse(String reason) {
        if (!isAttached || dropView == null) {
            destroyOverlay(reason);
            return;
        }
        if (dropView != null) Log.i(TAG, "hideOverlay: " + reason);
        animGen++;
        animActive = false;
        uiHandler.removeCallbacks(lockscreenTimeoutRunnable);
        try {
            dropView.resetStandby();
            dropView.setAlpha(1f);
            dropView.setVisibility(View.INVISIBLE);
        } catch (Throwable t) {
            destroyOverlay(reason);
        }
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

    private boolean isCustomIconEnabled() {
        return PrefsHelper.getPrefs(this).getInt("icon_type", LiquidDropView.ICON_NONE) != LiquidDropView.ICON_NONE;
    }

    private boolean isInteractiveDisplay() {
        if (!isScreenOn()) return false;
        if (displayManager == null) return true;
        android.view.Display d = displayManager.getDisplay(android.view.Display.DEFAULT_DISPLAY);
        return d == null || d.getState() == android.view.Display.STATE_ON;
    }

    private String currentIconSignature() {
        SharedPreferences sp = PrefsHelper.getPrefs(this);
        return sp.getInt("icon_type", 0) + "|" + sp.getInt("icon_preset_id", 0) + "|"
            + sp.getInt("icon_size", 260) + "|" + sp.getString("custom_symbol", "👻") + "|"
            + sp.getFloat("icon_crop_scale", 1f) + "|" + sp.getFloat("icon_crop_dx", 0f) + "|"
            + sp.getFloat("icon_crop_dy", 0f) + "|" + sp.getLong("icon_updated_ms", 0L) + "|"
            + sp.getInt("pos_x", 540) + "|" + sp.getInt("pos_y", 1750);
    }

    private void registerIconPrefsListener() {
        if (observedPrefs != null) observedPrefs.unregisterOnSharedPreferenceChangeListener(iconPrefsListener);
        observedPrefs = PrefsHelper.getPrefs(this);
        observedPrefs.registerOnSharedPreferenceChangeListener(iconPrefsListener);
        iconConfigSignature = currentIconSignature();
        refreshHotPrefsCache();
    }

    private void hideIconImmediately() {
        iconCtl.onFingerDown(SystemClock.uptimeMillis());
        scheduleIconVisibilityTick();
        iconSuppressed = true;
        iconSuppressedAt = SystemClock.uptimeMillis();
        uiHandler.removeCallbacks(restoreIconRunnable);
        if (iconOverlayView != null) {
            iconOverlayView.animate().cancel();
            iconOverlayView.setAlpha(0f);
            iconOverlayView.setVisibility(View.INVISIBLE);
        }
    }

    private void scheduleIconRestore() {
        uiHandler.removeCallbacks(restoreIconRunnable);
        iconCtl.onFingerUp(SystemClock.uptimeMillis());
        uiHandler.postDelayed(restoreIconRunnable, IconVisibilityController.RESTORE_DELAY_MS);
        scheduleIconVisibilityTick();
    }

    private void removeIconOverlay() {
        if (iconOverlayView != null) {
            LiquidDropView old = iconOverlayView;
            iconOverlayView = null;
            old.setVisibility(View.GONE);
            try {
                if (wm != null) wm.removeViewImmediate(old);
            } catch (Throwable ignored) {}
        }
    }

    private void syncIconOverlay() {
        if (wm == null || !connected) return;
        if (!isLocked() || (!isInteractiveDisplay() && !allowIconWhileScreenOff) || blockedByNonFp || !isCustomIconEnabled()) {
            removeIconOverlay();
            return;
        }
        if (iconSuppressed) {
            if (iconOverlayView != null) {
                iconOverlayView.setAlpha(0f);
                iconOverlayView.setVisibility(View.INVISIBLE);
            }
            return;
        }
        if (iconOverlayView != null) {
            if (iconOverlayView.isAttachedToWindow()) {
                if (iconOverlayView.getVisibility() != View.VISIBLE) {
                    iconOverlayView.animate().cancel();
                    iconOverlayView.resetIdleIcon();
                    iconOverlayView.setVisibility(View.VISIBLE);
                    iconOverlayView.setAlpha(1f);
                }
                return;
            }
            removeIconOverlay();
        }
        try {
            SharedPreferences sp = PrefsHelper.getPrefs(this);
            int[] screen = WallpaperExtractor.screenSize(this);
            int cx = sp.getInt("pos_x", screen[0] / 2);
            int cy = sp.getInt("pos_y", Math.round(screen[1] * 0.73f));
            int size = Math.max(80, Math.min(600, sp.getInt("icon_size", 260)));
            // Leave room for the icon without covering more of the lock screen than necessary.
            int box = Math.round(size * 1.15f);
            LiquidDropView view = new LiquidDropView(this);
            view.setPreviewMode(false);
            view.setLayerType(View.LAYER_TYPE_HARDWARE, null);
            view.setGeometry(box / 2f, box / 2f, size, size);
            view.loadIconFromPrefs(sp);
            view.refreshThemeColors();

            WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                box, box, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                    | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                    | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                    | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT);
            params.gravity = Gravity.TOP | Gravity.START;
            params.x = cx - box / 2;
            params.y = cy - box / 2;
            params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            wm.addView(view, params);
            iconOverlayView = view;
        } catch (Throwable t) {
            Log.w(TAG, "icon overlay mount failed", t);
            removeIconOverlay();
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

    private void runWallpaperExtractNow(boolean force) {
        if (!PrefsHelper.isUserUnlocked(this) || bgPool.isShutdown()) return;
        if (WallpaperExtractor.hasCustomWallpaper(this)) {
            loadWallpaperFromDisk();
            return;
        }
        bgPool.execute(() -> {
            try {
                Bitmap ready = force
                    ? WallpaperExtractor.extractAndSave(this)
                    : WallpaperExtractor.extractAndSaveIfChanged(this);
                if (ready != null) applyWallpaper(ready);
            } catch (Throwable t) {
                Log.i(TAG, "runWallpaperExtractNow failed: " + t);
            }
        });
    }

    private boolean wallpaperApplyDeferred = false;

    private void refreshWallpaperOnView() {
        // v3.4: rebinding the wallpaper shader (and its blurred copy) while the unlock animation
        // is playing can stall frames. Apply it once the animation is over.
        if (animActive && isAttached && dropView != null && dropView.isRunning()) {
            wallpaperApplyDeferred = true;
            return;
        }
        wallpaperApplyDeferred = false;
        if (isAttached && dropView != null && dropParams != null && wallpaperCache != null && !wallpaperCache.isRecycled()) {
            int[] sz = WallpaperExtractor.screenSize(this);
            dropView.setBackground(wallpaperCache, sz[0], sz[1], dropParams.x, dropParams.y);
            if (dropView.getVisibility() == View.VISIBLE) dropView.invalidate();
        }
    }

    @Override public void onInterrupt() {
        destroyOverlay("interrupt");
    }

    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        refreshWallpaperOnView();
        removeIconOverlay();
        syncIconOverlay();
    }

    @Override public boolean onUnbind(Intent intent) {
        connected = false;
        removeIconOverlay();
        stopMonitor();
        destroyOverlay("unbind");
        return super.onUnbind(intent);
    }

    @Override public void onDestroy() {
        connected = false;
        removeIconOverlay();
        if (displayManager != null) displayManager.unregisterDisplayListener(displayListener);
        if (observedPrefs != null) {
            observedPrefs.unregisterOnSharedPreferenceChangeListener(iconPrefsListener);
            observedPrefs = null;
        }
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
