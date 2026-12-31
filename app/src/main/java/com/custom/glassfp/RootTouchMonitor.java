package com.custom.glassfp;

import android.content.Context;
import android.graphics.Rect;
import android.util.Log;
import android.view.Display;
import android.view.Surface;
import android.view.WindowManager;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Passive kernel-level touchscreen monitor. SystemUI's UdfpsController consumes touches
 * directly on the optical fingerprint sensor; reading raw /dev/input events sees every touch.
 */
public class RootTouchMonitor {

    private static final String TAG = "GlassFP-RootTouch";

    private static final int EV_SYN = 0x0000;
    private static final int SYN_REPORT = 0x0000;
    private static final int EV_KEY = 0x0001;
    private static final int BTN_TOUCH = 0x014a;
    private static final int EV_ABS = 0x0003;
    private static final int ABS_MT_SLOT = 0x002f;
    private static final int ABS_MT_POSITION_X = 0x0035;
    private static final int ABS_MT_POSITION_Y = 0x0036;
    private static final int ABS_MT_TRACKING_ID = 0x0039;

    private static final int MAX_SLOTS = 16;
    /** Persistent reader: restart forever (with capped backoff) if the root process dies. */

    private static final Pattern DEVICE_HEADER_PATTERN =
        Pattern.compile("^add device\\s+\\d+:\\s*(/dev/input/event\\d+)\\s*$");
    private static final Pattern DEVICE_NAME_PATTERN =
        Pattern.compile("^\\s*name:\\s*\"(.*)\"\\s*$");
    private static final Pattern ABS_X_PATTERN =
        Pattern.compile("(?:^\\s*|ABS\\s*\\(0003\\):\\s*)0035\\s*:.*\\bmin\\s+(-?\\d+)\\s*,\\s*max\\s+(-?\\d+)");
    private static final Pattern ABS_Y_PATTERN =
        Pattern.compile("(?:^\\s*|ABS\\s*\\(0003\\):\\s*)0036\\s*:.*\\bmin\\s+(-?\\d+)\\s*,\\s*max\\s+(-?\\d+)");

    public interface TouchListener {
        void onTouchDown(float screenX, float screenY);
        default void onTouchUp() {}
    }

    public static final class TouchDeviceInfo {
        public final String path;
        public final String name;
        public final int minX;
        public final int maxX;
        public final int minY;
        public final int maxY;
        public final boolean directProp;

        public TouchDeviceInfo(String path, String name, int minX, int maxX, int minY, int maxY, boolean directProp) {
            this.path = path;
            this.name = name != null ? name : "";
            this.minX = minX;
            this.maxX = maxX;
            this.minY = minY;
            this.maxY = maxY;
            this.directProp = directProp;
        }

        public String shortLabel() {
            if (name.isEmpty()) return path;
            return path + " (" + name + ")";
        }
    }

    /**
     * Stateless-friendly parser for raw `getevent /dev/input/eventX` hex lines.
     * Supports both Linux Multitouch Type B (slots + ABS_MT_TRACKING_ID) and Type A (BTN_TOUCH).
     */
    static final class MtEventParser {
        private final int[] slotX = new int[MAX_SLOTS];
        private final int[] slotY = new int[MAX_SLOTS];
        private final boolean[] slotHasX = new boolean[MAX_SLOTS];
        private final boolean[] slotHasY = new boolean[MAX_SLOTS];
        private final boolean[] slotDown = new boolean[MAX_SLOTS];
        private final boolean[] slotNewDown = new boolean[MAX_SLOTS];
        private int currentSlot = 0;
        private boolean btnTouchDown = false;
        private boolean btnTouchNewDown = false;
        private boolean sawTrackingId = false;

        private boolean releasePending = false;

        interface RawTouchCallback {
            void onRawTouchDown(int rawX, int rawY);
            default void onRawTouchUp() {}
        }

        void reset() {
            releasePending = false;
            currentSlot = 0;
            btnTouchDown = false;
            btnTouchNewDown = false;
            sawTrackingId = false;
            for (int i = 0; i < MAX_SLOTS; i++) {
                slotHasX[i] = false;
                slotHasY[i] = false;
                slotDown[i] = false;
                slotNewDown[i] = false;
            }
        }

        void feedLine(String line, RawTouchCallback cb) {
            if (line == null) return;
            String trimmed = line.trim();
            if (trimmed.isEmpty()) return;

            String[] parts = trimmed.split("\\s+");
            if (parts.length < 3) return;

            final int type;
            final int code;
            final int value;
            try {
                type = Integer.parseInt(parts[0], 16);
                code = Integer.parseInt(parts[1], 16);
                value = (int) Long.parseLong(parts[2], 16);
            } catch (NumberFormatException ignored) {
                return;
            }

            feedEvent(type, code, value, cb);
        }

        /** Handles one decoded input_event (from binary struct or text line). */
        void feedEvent(int type, int code, int value, RawTouchCallback cb) {
            if (type == EV_ABS) {
                if (code == ABS_MT_SLOT) {
                    currentSlot = (value >= 0 && value < MAX_SLOTS) ? value : 0;
                } else if (code == ABS_MT_TRACKING_ID) {
                    sawTrackingId = true;
                    if (value == -1) {
                        if (slotDown[currentSlot]) releasePending = true;
                        slotDown[currentSlot] = false;
                        slotNewDown[currentSlot] = false;
                    } else {
                        if (!slotDown[currentSlot]) {
                            slotDown[currentSlot] = true;
                            slotNewDown[currentSlot] = true;
                        }
                    }
                } else if (code == ABS_MT_POSITION_X) {
                    slotX[currentSlot] = value;
                    slotHasX[currentSlot] = true;
                } else if (code == ABS_MT_POSITION_Y) {
                    slotY[currentSlot] = value;
                    slotHasY[currentSlot] = true;
                }
            } else if (type == EV_KEY && code == BTN_TOUCH) {
                if (value == 1) {
                    if (!btnTouchDown) {
                        btnTouchNewDown = true;
                    }
                    btnTouchDown = true;
                } else if (value == 0) {
                    if (btnTouchDown) releasePending = true;
                    btnTouchDown = false;
                    btnTouchNewDown = false;
                }
            } else if (type == EV_SYN && code == SYN_REPORT) {
                boolean emitted = false;
                for (int s = 0; s < MAX_SLOTS; s++) {
                    if (slotNewDown[s]) {
                        slotNewDown[s] = false;
                        if (slotHasX[s] && slotHasY[s]) {
                            emitted = true;
                            if (cb != null) {
                                cb.onRawTouchDown(slotX[s], slotY[s]);
                            }
                        }
                    }
                }
                if (!emitted && !sawTrackingId && btnTouchNewDown) {
                    if (slotHasX[0] && slotHasY[0] && cb != null) {
                        cb.onRawTouchDown(slotX[0], slotY[0]);
                    }
                }
                btnTouchNewDown = false;
                if (releasePending) {
                    releasePending = false;
                    boolean anyDown = btnTouchDown;
                    for (int s = 0; s < MAX_SLOTS; s++) anyDown |= slotDown[s];
                    if (!anyDown && cb != null) cb.onRawTouchUp();
                }
            }
        }
    }

    static final int EVENT_SIZE_64 = 24;
    static final int EVENT_SIZE_32 = 16;

    static int nativeEventSize() {
        try {
            return android.os.Process.is64Bit() ? EVENT_SIZE_64 : EVENT_SIZE_32;
        } catch (Throwable t) {
            return EVENT_SIZE_64;
        }
    }

    private static int u16le(byte[] b, int off) {
        return (b[off] & 0xff) | ((b[off + 1] & 0xff) << 8);
    }

    private static int i32le(byte[] b, int off) {
        return (b[off] & 0xff)
            | ((b[off + 1] & 0xff) << 8)
            | ((b[off + 2] & 0xff) << 16)
            | ((b[off + 3] & 0xff) << 24);
    }

    /**
     * Decodes one little-endian Linux `struct input_event` into out = {type, code, value}.
     * 64-bit: timeval 2x8 bytes, type@16, code@18, value@20 (24 bytes).
     * 32-bit: timeval 2x4 bytes, type@8, code@10, value@12 (16 bytes).
     */
    static boolean decodeInputEvent(byte[] buf, int off, int eventSize, int[] out) {
        if (buf == null || out == null || out.length < 3) return false;
        final int hdr;
        if (eventSize == EVENT_SIZE_64) hdr = 16;
        else if (eventSize == EVENT_SIZE_32) hdr = 8;
        else return false;
        if (off < 0 || off + eventSize > buf.length) return false;
        out[0] = u16le(buf, off + hdr);
        out[1] = u16le(buf, off + hdr + 2);
        out[2] = i32le(buf, off + hdr + 4);
        return true;
    }

    /** Reads exactly len bytes; returns false on EOF before len bytes. */
    static boolean readFully(InputStream in, byte[] buf, int len) throws java.io.IOException {
        int got = 0;
        while (got < len) {
            int n = in.read(buf, got, len - got);
            if (n < 0) return false;
            got += n;
        }
        return true;
    }

    private final Context appContext;
    private final WindowManager wm;
    private final TouchListener listener;

    private final Object lock = new Object();
    private volatile boolean running = false;
    /** False while unlocked: events are read and dropped in the reader thread. */
    private volatile boolean accepting = true;
    private volatile int acceptEpoch = 0;
    private volatile int startCount = 0;
    private volatile Process activeProcess = null;
    private Thread workerThread = null;
    private static volatile TouchDeviceInfo sharedCachedDevice = null;
    private volatile TouchDeviceInfo cachedDevice = sharedCachedDevice;
    private volatile int catPid = -1;
    private final int eventSize = nativeEventSize();
    private int cachedScreenW = 0;
    private int cachedScreenH = 0;
    private int cachedRotation = Surface.ROTATION_0;
    private long cachedMetricsAtMs = 0L;

    public RootTouchMonitor(Context context, WindowManager wm, TouchListener listener) {
        this.appContext = context.getApplicationContext();
        this.wm = wm;
        this.listener = listener;
    }

    public boolean isRunning() {
        return running;
    }

    public int startCount() { return startCount; }

    public boolean isAccepting() { return accepting; }

    /**
     * Gates delivery without stopping the root reader. Resuming bumps an epoch so the parser
     * state from touches made while unlocked is discarded before the next event is parsed.
     */
    public void setAccepting(boolean value) {
        if (accepting == value) return;
        if (value) acceptEpoch++;
        accepting = value;
    }

    public TouchDeviceInfo getCachedDevice() {
        return cachedDevice != null ? cachedDevice : sharedCachedDevice;
    }

    public static TouchDeviceInfo getSharedCachedDevice() {
        return sharedCachedDevice;
    }

    public void start() {
        synchronized (lock) {
            if (running) return;
            running = true;
            startCount++;
            Log.i(TAG, "start() requested, eventSize=" + eventSize);
            workerThread = new Thread(this::runLoop, "GlassFP-RootTouch");
            workerThread.setDaemon(true);
            workerThread.start();
        }
    }

    public void stop() {
        Process procToKill;
        Thread threadToInterrupt;
        synchronized (lock) {
            if (!running && activeProcess == null) return;
            running = false;
            procToKill = activeProcess;
            activeProcess = null;
            threadToInterrupt = workerThread;
            workerThread = null;
        }
        if (procToKill != null || threadToInterrupt != null) {
            Log.i(TAG, "stop() called");
        }
        // Closing su's stdin makes the wrapper kill its cat child; no extra su session.
        destroyProcessQuietly(procToKill);
        if (threadToInterrupt != null) {
            threadToInterrupt.interrupt();
        }
    }

    /**
     * Streams raw input events. The shell reports its own PID and then execs cat, so that PID
     * is the cat process itself.
     */
    /**
     * Streams raw input events. cat runs as a child; when the app closes the su pipe (stdin EOF)
     * or su exits, the wrapper kills cat, so stopping never needs a separate root kill command.
     */
    static String monitorCommand(String path) {
        return "exec 3<&0; cat " + path + " & CPID=$!; echo GLASSFP_PID=$CPID >&2; "
            + "( read -r _ <&3; kill $CPID 2>/dev/null ) >/dev/null 2>&1 & WPID=$!; "
            + "trap 'kill $CPID $WPID 2>/dev/null' EXIT HUP TERM INT; "
            + "wait $CPID";
    }

    private void runLoop() {
        try {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_DISPLAY);
        } catch (Throwable ignored) {}
        int restarts = 0;
        while (running) {
            TouchDeviceInfo dev = cachedDevice != null ? cachedDevice : sharedCachedDevice;
            if (dev == null) {
                dev = discoverTouchDevice();
                cachedDevice = dev;
                if (dev != null) sharedCachedDevice = dev;
            } else {
                cachedDevice = dev;
            }
            if (dev == null) {
                Log.w(TAG, "No touchscreen device found via getevent -p (or root denied); retrying");
                restarts++;
                try {
                    Thread.sleep(PersistentReaderPolicy.restartBackoffMs(restarts));
                } catch (InterruptedException e) {
                    return;
                }
                continue;
            }

            Process proc = null;
            try {
                // `getevent` uses stdio printf without fflush; on a pipe Bionic fully buffers
                // stdout (4 KB), so single taps (~150 B) never arrive. Toybox `cat` writes raw
                // struct input_event bytes with direct write() syscalls — no buffering.
                // cat runs in background so its PID can be reported on stderr and killed on stop().
                String cmd = monitorCommand(dev.path);
                long suStartNs = PerfStats.DEBUG_PERF ? System.nanoTime() : 0L;
                proc = new ProcessBuilder("su", "-c", cmd)
                    .redirectErrorStream(false)
                    .start();
                if (PerfStats.DEBUG_PERF) PerfStats.logRootExec("root-touch:cat " + dev.path, suStartNs);
                synchronized (lock) {
                    if (!running) {
                        destroyProcessQuietly(proc);
                        return;
                    }
                    activeProcess = proc;
                }

                final ByteArrayOutputStream errBuf = new ByteArrayOutputStream();
                final Process errProc = proc;
                Thread errThread = new Thread(() -> drainStderr(errProc, errBuf), "GlassFP-RootTouch-err");
                errThread.setDaemon(true);
                errThread.start();

                Log.i(TAG, "monitoring " + dev.path + " (" + dev.name + ") via raw cat, eventSize=" + eventSize
                    + ", x=" + dev.minX + ".." + dev.maxX + ", y=" + dev.minY + ".." + dev.maxY);

                final TouchDeviceInfo activeDev = dev;
                final MtEventParser parser = new MtEventParser();
                final byte[] buf = new byte[eventSize];
                final int[] ev = new int[3];
                long eventsRead = 0;
                int seenEpoch = acceptEpoch;
                boolean wasAccepting = accepting;
                InputStream in = proc.getInputStream();
                final MtEventParser.RawTouchCallback callback = new MtEventParser.RawTouchCallback() {
                    @Override public void onRawTouchDown(int rawX, int rawY) {
                        dispatchTouch(activeDev, rawX, rawY);
                    }
                    @Override public void onRawTouchUp() {
                        if (running && listener != null) listener.onTouchUp();
                    }
                };
                while (running && readFully(in, buf, eventSize)) {
                    eventsRead++;
                    boolean acc = accepting;
                    if (!acc) {
                        // Unlocked: drop the event without decoding or posting to the main thread.
                        wasAccepting = false;
                        continue;
                    }
                    int epoch = acceptEpoch;
                    if (!wasAccepting || epoch != seenEpoch) {
                        // Acceptance resumed: forget slot state left over from unlocked touches.
                        parser.reset();
                        seenEpoch = epoch;
                        wasAccepting = true;
                    }
                    if (!decodeInputEvent(buf, 0, eventSize, ev)) break;
                    parser.feedEvent(ev[0], ev[1], ev[2], callback);
                }

                if (running) {
                    int exit = -1;
                    try {
                        if (proc.waitFor(1, TimeUnit.SECONDS)) exit = proc.exitValue();
                    } catch (Throwable ignored) {}
                    try { errThread.join(500); } catch (InterruptedException ignored) {}
                    String err;
                    synchronized (errBuf) { err = errBuf.toString("UTF-8").trim(); }
                    Log.w(TAG, "cat on " + dev.path + " ended unexpectedly after " + eventsRead
                        + " events, exit=" + exit + (err.isEmpty() ? "" : ", stderr: " + err));
                }
            } catch (Throwable t) {
                if (running) {
                    Log.w(TAG, "raw input loop interrupted/error: " + t.getMessage());
                }
            } finally {
                synchronized (lock) {
                    if (activeProcess == proc) {
                        activeProcess = null;
                    }
                }
                destroyProcessQuietly(proc);
            }

            if (!running) return;
            restarts = Math.min(restarts + 1, 64);
            cachedDevice = null; // re-discover on unexpected exit
            sharedCachedDevice = null;
            try {
                Thread.sleep(PersistentReaderPolicy.restartBackoffMs(restarts));
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    private void drainStderr(Process proc, ByteArrayOutputStream errBuf) {
        try (InputStream es = proc.getErrorStream()) {
            byte[] tmp = new byte[256];
            StringBuilder line = new StringBuilder();
            int n;
            while ((n = es.read(tmp)) >= 0) {
                synchronized (errBuf) {
                    if (errBuf.size() < 4096) errBuf.write(tmp, 0, n);
                }
                for (int i = 0; i < n; i++) {
                    char c = (char) (tmp[i] & 0xff);
                    if (c == '\n') {
                        String s = line.toString().trim();
                        line.setLength(0);
                        if (s.startsWith("GLASSFP_PID=")) {
                            try {
                                int reported = Integer.parseInt(s.substring("GLASSFP_PID=".length()).trim());
                                catPid = reported;
                                Log.i(TAG, "cat pid=" + reported);
                                // Stopped before the root shell reported its PID: close the pipe.
                                if (!running || activeProcess != proc) destroyProcessQuietly(proc);
                            } catch (NumberFormatException ignored) {}
                        }
                    } else {
                        line.append(c);
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    private void refreshDisplayMetricsIfStale() {
        long now = android.os.SystemClock.uptimeMillis();
        if (cachedScreenW > 0 && cachedScreenH > 0 && (now - cachedMetricsAtMs) < 5_000L) return;
        cachedScreenW = getScreenWidth();
        cachedScreenH = getScreenHeight();
        cachedRotation = getDisplayRotation();
        cachedMetricsAtMs = now;
    }

    private void dispatchTouch(TouchDeviceInfo dev, int rawX, int rawY) {
        if (!running || listener == null) return;
        refreshDisplayMetricsIfStale();
        float[] pt = mapRawToScreen(dev, rawX, rawY, cachedScreenW, cachedScreenH, cachedRotation);
        if (PerfStats.DEBUG_PERF) {
            Log.i(TAG, "raw touch down raw=(" + rawX + "," + rawY + ") screen=("
                + Math.round(pt[0]) + "," + Math.round(pt[1]) + ")");
        }
        listener.onTouchDown(pt[0], pt[1]);
    }

    private int getScreenWidth() {
        try {
            Rect bounds = wm.getMaximumWindowMetrics().getBounds();
            if (bounds.width() > 0) return bounds.width();
        } catch (Throwable ignored) {}
        return appContext.getResources().getDisplayMetrics().widthPixels;
    }

    private int getScreenHeight() {
        try {
            Rect bounds = wm.getMaximumWindowMetrics().getBounds();
            if (bounds.height() > 0) return bounds.height();
        } catch (Throwable ignored) {}
        return appContext.getResources().getDisplayMetrics().heightPixels;
    }

    private int getDisplayRotation() {
        try {
            Display d = appContext.getDisplay();
            if (d != null) return d.getRotation();
        } catch (Throwable ignored) {}
        try {
            @SuppressWarnings("deprecation")
            Display d = wm.getDefaultDisplay();
            if (d != null) return d.getRotation();
        } catch (Throwable ignored) {}
        return Surface.ROTATION_0;
    }

    /**
     * Maps raw panel coordinates (natural portrait orientation) to current screen pixel coordinates.
     */
    static float[] mapRawToScreen(
        TouchDeviceInfo dev,
        int rawX,
        int rawY,
        int screenW,
        int screenH,
        int rotation
    ) {
        float spanX = Math.max(1f, (float) (dev.maxX - dev.minX));
        float spanY = Math.max(1f, (float) (dev.maxY - dev.minY));
        float nx = clamp01((rawX - dev.minX) / spanX);
        float ny = clamp01((rawY - dev.minY) / spanY);

        final float px;
        final float py;
        switch (rotation) {
            case Surface.ROTATION_90:
                px = ny * screenW;
                py = (1f - nx) * screenH;
                break;
            case Surface.ROTATION_180:
                px = (1f - nx) * screenW;
                py = (1f - ny) * screenH;
                break;
            case Surface.ROTATION_270:
                px = (1f - ny) * screenW;
                py = nx * screenH;
                break;
            case Surface.ROTATION_0:
            default:
                px = nx * screenW;
                py = ny * screenH;
                break;
        }
        return new float[]{px, py};
    }

    private static float clamp01(float v) {
        if (v < 0f) return 0f;
        if (v > 1f) return 1f;
        return v;
    }

    public static TouchDeviceInfo discoverTouchDevice() {
        try {
            // Through the persistent root shell: no extra su session.
            String out = RootShell.exec("getevent -p", 5_000);
            if (out == null) return null;
            return parseGeteventP(out);
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * Parses the output of `getevent -p` and selects the primary direct touchscreen device.
     */
    static TouchDeviceInfo parseGeteventP(String output) {
        if (output == null || output.isEmpty()) return null;

        List<TouchDeviceInfo> candidates = new ArrayList<>();
        String curPath = null;
        String curName = "";
        boolean hasX = false;
        boolean hasY = false;
        int minX = 0, maxX = 0, minY = 0, maxY = 0;
        boolean inProps = false;
        boolean directProp = false;

        String[] lines = output.split("\\r?\\n");
        for (String line : lines) {
            Matcher hdr = DEVICE_HEADER_PATTERN.matcher(line);
            if (hdr.matches()) {
                if (curPath != null && hasX && hasY && maxX > minX && maxY > minY) {
                    candidates.add(new TouchDeviceInfo(curPath, curName, minX, maxX, minY, maxY, directProp));
                }
                curPath = hdr.group(1);
                curName = "";
                hasX = false;
                hasY = false;
                minX = maxX = minY = maxY = 0;
                inProps = false;
                directProp = false;
                continue;
            }
            if (curPath == null) continue;

            Matcher nm = DEVICE_NAME_PATTERN.matcher(line);
            if (nm.matches()) {
                curName = nm.group(1);
                continue;
            }

            if (line.contains("input props:")) {
                inProps = true;
                continue;
            }
            if (inProps) {
                String trimmed = line.trim();
                if (trimmed.contains("INPUT_PROP_DIRECT") || trimmed.equals("0001")) {
                    directProp = true;
                } else if (!trimmed.isEmpty() && !trimmed.startsWith("INPUT_PROP_") && !trimmed.matches("[0-9a-fA-F]{4}")) {
                    inProps = false;
                }
            }

            Matcher mx = ABS_X_PATTERN.matcher(line);
            if (mx.find()) {
                try {
                    minX = Integer.parseInt(mx.group(1));
                    maxX = Integer.parseInt(mx.group(2));
                    hasX = true;
                } catch (NumberFormatException ignored) {}
                continue;
            }

            Matcher my = ABS_Y_PATTERN.matcher(line);
            if (my.find()) {
                try {
                    minY = Integer.parseInt(my.group(1));
                    maxY = Integer.parseInt(my.group(2));
                    hasY = true;
                } catch (NumberFormatException ignored) {}
            }
        }

        if (curPath != null && hasX && hasY && maxX > minX && maxY > minY) {
            candidates.add(new TouchDeviceInfo(curPath, curName, minX, maxX, minY, maxY, directProp));
        }

        if (candidates.isEmpty()) return null;

        TouchDeviceInfo best = null;
        int bestScore = Integer.MIN_VALUE;
        for (TouchDeviceInfo c : candidates) {
            int score = scoreCandidate(c);
            if (score > bestScore) {
                bestScore = score;
                best = c;
            }
        }
        return best;
    }

    private static int scoreCandidate(TouchDeviceInfo c) {
        int score = 0;
        String low = c.name.toLowerCase(Locale.ROOT);
        if (c.directProp) score += 50;
        if (low.contains("touch") || low.contains("fts") || low.contains("synaptics")
            || low.contains("goodix") || low.contains("sec_ts") || low.contains("novatek")
            || low.contains("focaltech") || low.contains("himax") || low.contains("ilitek")
            || low.contains("stmicro") || low.contains("goog_touch") || low.contains("gti")) {
            score += 30;
        }
        if (low.contains("stylus") || low.contains("pen") || low.contains("fingerprint")
            || low.contains("uinput") || low.contains("virtual")) {
            score -= 40;
        }
        if ((c.maxX - c.minX) >= 300 && (c.maxY - c.minY) >= 500) {
            score += 20;
        }
        return score;
    }

    private static void destroyProcessQuietly(Process p) {
        if (p == null) return;
        try { p.getOutputStream().close(); } catch (Throwable ignored) {}
        try {
            p.destroy();
            if (p.isAlive()) {
                p.destroyForcibly();
            }
        } catch (Throwable ignored) {}
    }
}
