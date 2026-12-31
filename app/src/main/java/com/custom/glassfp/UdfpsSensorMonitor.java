package com.custom.glassfp;

import android.os.SystemClock;
import android.util.Log;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads a narrow, logd-filtered stream of fingerprint events while the device is locked. */
public final class UdfpsSensorMonitor {
    public enum Event { NONE, FINGER_DOWN, AUTH_SUCCEEDED, FINGER_UP, AUTH_FAILED }

    public interface Listener {
        void onUdfpsEvent(Event event);
    }

    private static final String TAG = "GlassFP-Udfps";
    static final long DEBOUNCE_MS = 350L;

    static final String LOGCAT_COMMAND =
        "logcat -T 1 -v brief UdfpsController:V UdfpsControllerOverlay:V UdfpsView:V "
        + "Fingerprint21:V FingerprintService:V BiometricService:V BiometricScheduler:V "
        + "DeviceEntryUdfpsInteractor:V KeyguardUpdateMonitor:V "
        + "Biometrics/AuthenticationClient:V FingerprintAuthenticationClient:V UdfpsDisplayMode:V '*:S'";

    private static final Set<String> UDFPS_TAGS = new HashSet<>(Arrays.asList(
        "udfspcontroller", "udfpscontroller", "udfpscontrolleroverlay", "udfpsview",
        "deviceentryudfpsinteractor", "udfpsdisplaymode"));
    private static final Set<String> AUTH_TAGS = new HashSet<>(Arrays.asList(
        "fingerprint21", "fingerprintservice", "biometricservice", "biometricscheduler",
        "keyguardupdatemonitor", "biometrics/authenticationclient", "fingerprintauthenticationclient"));

    private static final Pattern BRIEF = Pattern.compile(
        "^\\s*[VDIWEF]/([^(:]+?)\\s*(?:\\(\\s*\\d+\\s*\\))?\\s*:\\s?(.*)$");

    private static final Pattern DOWN = Pattern.compile(
        "onfingerdown|onpointerdown|onilluminated|requesthbm|dispatchonuiready|finger[ _-]?down|pointer[ _-]?down");
    private static final Pattern UP = Pattern.compile(
        "onfingerup|onpointerup|unconfiguredisplay|finger[ _-]?up|pointer[ _-]?up");
    private static final Pattern FAILED = Pattern.compile(
        "onauthenticationfailed|onauthenticated\\s*\\(\\s*false|authenticated\\s*[=:]\\s*false|handleauthenticationrejected");
    private static final Pattern SUCCESS = Pattern.compile(
        "onauthenticated\\s*\\(\\s*true|authenticated\\s*[=:]\\s*true|onauthenticationsucceeded|onbiometricauthenticated|onfingerprintauthenticated|handlefingerprintauthenticated|handleauthenticationsucceeded");

    static Event classifyLine(String line) {
        if (line == null || line.isEmpty()) return Event.NONE;
        Matcher m = BRIEF.matcher(line);
        if (!m.matches()) return Event.NONE;
        String tag = m.group(1).trim().toLowerCase(Locale.ROOT);
        String msg = m.group(2).trim().toLowerCase(Locale.ROOT);
        boolean udfps = UDFPS_TAGS.contains(tag);
        if (!udfps && !AUTH_TAGS.contains(tag)) return Event.NONE;
        if (msg.isEmpty()) return Event.NONE;

        // Ignore errors and passive overlay messages that merely mention fingerprint methods.
        if (msg.contains("remote exception") || msg.contains("null request")
            || msg.contains("mismatched") || msg.contains("no matching provider")
            || msg.contains("ignoring") || msg.contains("without a preceding")
            || msg.contains("showudfpsoverlay") || msg.contains("hideudfpsoverlay")) {
            return Event.NONE;
        }
        if (msg.contains("faceauthentication") || msg.contains("face unlock")
            || msg.contains("faceunlock") || msg.contains("modality: face")
            || msg.contains("modality(face") || msg.contains("source=face")
            || msg.contains("sourcetype=face")) {
            return Event.NONE;
        }

        if (tag.equals("biometricscheduler")) {
            // AOSP logs this unconditionally when a fingerprint authentication client finishes.
            if ((msg.startsWith("[finishing]") || msg.startsWith("[client finished]"))
                && msg.contains("fingerprintauthenticationclient")
                && msg.contains("success: true")) {
                return Event.AUTH_SUCCEEDED;
            }
        }

        if (FAILED.matcher(msg).find()) return Event.AUTH_FAILED;
        if (SUCCESS.matcher(msg).find()) return Event.AUTH_SUCCEEDED;

        if (UP.matcher(msg).find()) return Event.FINGER_UP;

        if (udfps) {
            if (DOWN.matcher(msg).find()) return Event.FINGER_DOWN;
            if (msg.contains("configuredisplay")) return Event.FINGER_DOWN;
            if (msg.contains("lhbm") || msg.contains("hbm")) {
                if (msg.contains("disable") || msg.contains("off") || msg.contains("false")
                    || msg.contains("=0") || msg.contains("= 0")) return Event.FINGER_UP;
                if (msg.contains("enable") || msg.contains("on") || msg.contains("true")
                    || msg.contains("=1") || msg.contains("= 1")) return Event.FINGER_DOWN;
            }
            if (tag.equals("udfpsdisplaymode")) {
                if (msg.equals("enable") || msg.startsWith("enable |") && !msg.contains("already")) {
                    return Event.FINGER_DOWN;
                }
                if (msg.equals("disable")) return Event.FINGER_UP;
            }
        }

        if (!udfps) {
            if (msg.contains("onpointerdown") || msg.contains("onfingerdown")) return Event.FINGER_DOWN;
            if (msg.contains("onacquired") || msg.contains("onauthenticationacquired")) {
                if (msg.contains("vendor") || msg.contains("idle") || msg.contains("finger_up")
                    || msg.contains("fingerup")) return Event.NONE;
                return Event.FINGER_DOWN;
            }
        }
        return Event.NONE;
    }

    /** Deduplicates bursts produced by a single fingerprint press. */
    static final class Debouncer {
        private long lastDown = -1L;
        private long lastSuccess = -1L;
        private boolean released = false;

        boolean accept(Event e, long now) {
            switch (e) {
                case FINGER_DOWN:
                    if (lastDown >= 0 && now - lastDown < DEBOUNCE_MS) return false;
                    if (!released && lastSuccess >= 0 && now - lastSuccess < DEBOUNCE_MS) return false;
                    lastDown = now;
                    released = false;
                    return true;
                case AUTH_SUCCEEDED:
                    if (lastSuccess >= 0 && now - lastSuccess < DEBOUNCE_MS) return false;
                    lastSuccess = now;
                    return true;
                case FINGER_UP:
                    released = true;
                    return true;
                case AUTH_FAILED:
                    return true;
                default:
                    return false;
            }
        }
    }

    private final Listener listener;
    private final Object lock = new Object();
    private volatile boolean running = false;
    /** False while unlocked, unless a late fingerprint auth result is still expected. */
    private volatile boolean accepting = true;
    private volatile int startCount = 0;
    private Process process;
    private int childPid = -1;
    private Thread worker;

    public UdfpsSensorMonitor(Listener listener) {
        this.listener = listener;
    }

    public boolean isRunning() {
        return running;
    }

    public int startCount() { return startCount; }

    public boolean isAccepting() { return accepting; }

    /** Gates delivery without stopping the logcat reader. */
    public void setAccepting(boolean value) {
        accepting = value;
    }

    /**
     * Starts logcat from the current time so an old fingerprint event is not replayed.
     * The watcher stops logcat if the app closes the pipe or exits.
     */
    static String monitorCommand() {
        return "exec 3<&0; "
            + "T=$(date +%s); "
            + LOGCAT_COMMAND.replace("logcat -T 1", "logcat -T $T.000")
            + " 3<&- & LPID=$!; echo GLASSFP_UDFPS_PID=$LPID; "
            + "( read -r _ <&3; kill $LPID 2>/dev/null ) >/dev/null 2>&1 & WPID=$!; "
            + "trap 'kill $LPID $WPID 2>/dev/null' EXIT HUP TERM INT; "
            + "wait $LPID";
    }

    public void start() {
        synchronized (lock) {
            if (running) return;
            running = true;
            startCount++;
            worker = new Thread(this::runLoop, "GlassFP-Udfps");
            worker.setDaemon(true);
            worker.start();
        }
    }

    public void stop() {
        Process p;
        int pid;
        Thread w;
        synchronized (lock) {
            running = false;
            p = process;
            process = null;
            pid = childPid;
            childPid = -1;
            w = worker;
            worker = null;
        }
        cleanup(p, pid);
        if (w != null && w != Thread.currentThread()) w.interrupt();
    }

    private void runLoop() {
        try {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_DISPLAY);
        } catch (Throwable ignored) {}
        int failures = 0;
        final Debouncer debouncer = new Debouncer();
        // Persistent: keep restarting (capped backoff) for the whole service lifetime.
        while (running) {
            Process p = null;
            try {
                long suStartNs = PerfStats.DEBUG_PERF ? System.nanoTime() : 0L;
                p = new ProcessBuilder("su", "-c", monitorCommand()).redirectErrorStream(true).start();
                if (PerfStats.DEBUG_PERF) PerfStats.logRootExec("udfps:logcat", suStartNs);
                synchronized (lock) {
                    if (!running) {
                        cleanup(p, -1);
                        return;
                    }
                    process = p;
                }
                try (BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                    String line;
                    while (running && (line = br.readLine()) != null) {
                        if (line.startsWith("GLASSFP_UDFPS_PID=")) {
                            int pid = -1;
                            try { pid = Integer.parseInt(line.substring("GLASSFP_UDFPS_PID=".length()).trim()); }
                            catch (NumberFormatException ignored) {}
                            boolean stale;
                            synchronized (lock) {
                                stale = !running || process != p;
                                if (!stale) childPid = pid;
                            }
                            if (stale) cleanup(null, pid);
                            continue;
                        }
                        if (!accepting) {
                            // Unlocked: drop the line here, no classification side effects on main.
                            continue;
                        }
                        Event e = classifyLine(line);
                        if (e != Event.NONE && debouncer.accept(e, SystemClock.uptimeMillis())) {
                            Log.i(TAG, e + ": " + line);
                            listener.onUdfpsEvent(e);
                        }
                    }
                }
            } catch (Throwable t) {
                if (running) Log.w(TAG, "fingerprint log monitor error: " + t);
            } finally {
                int pid = -1;
                synchronized (lock) {
                    if (process == p) {
                        process = null;
                        pid = childPid;
                        childPid = -1;
                    }
                }
                cleanup(p, pid);
            }
            if (!running) return;
            failures = Math.min(failures + 1, 64);
            try {
                Thread.sleep(PersistentReaderPolicy.restartBackoffMs(failures));
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    private static void cleanup(Process p, int pid) {
        // Closing su stdin signals the watcher, which kills logcat. No extra su kill session.
        if (p != null) {
            try { p.getOutputStream().close(); } catch (Throwable ignored) {}
            try { p.destroy(); } catch (Throwable ignored) {}
        }
    }
}
