package com.custom.glassfp;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * One long-lived root shell (a single {@code su} session for the whole process lifetime).
 *
 * Every one-off root command (wallpaper stat/cat, module version, getevent -p, service re-arm,
 * UDFPS location) is sent through this shell's stdin instead of spawning a new {@code su}.
 * Each new {@code su} session makes Magisk start its own helper processes (uid-0 app_process),
 * which costs CPU exactly when the user is on the lockscreen.
 *
 * Output of each command is framed by a unique marker line that also carries the exit status.
 */
public final class RootShell {
    private static final Object LOCK = new Object();
    private static final AtomicInteger SEQ = new AtomicInteger();
    private static final String MARK = "__GLASSFP_END_";

    private static Process process;
    private static BufferedWriter writer;
    private static BufferedReader reader;
    private static volatile int spawnCount = 0;

    private RootShell() {}

    public static int spawnCount() { return spawnCount; }

    private static boolean alive() {
        if (process == null) return false;
        try {
            process.exitValue();
            return false;
        } catch (IllegalThreadStateException stillRunning) {
            return true;
        }
    }

    private static boolean ensureStarted() {
        if (alive()) return true;
        closeQuietly();
        try {
            long t0 = PerfStats.DEBUG_PERF ? System.nanoTime() : 0L;
            Process p = new ProcessBuilder("su", "-c", "sh").redirectErrorStream(true).start();
            spawnCount++;
            if (PerfStats.DEBUG_PERF) PerfStats.logRootExec("persistent-root-shell", t0);
            process = p;
            writer = new BufferedWriter(new OutputStreamWriter(p.getOutputStream(), StandardCharsets.UTF_8));
            reader = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8));
            return true;
        } catch (Throwable t) {
            closeQuietly();
            return false;
        }
    }

    private static void closeQuietly() {
        Process p = process;
        process = null;
        writer = null;
        reader = null;
        if (p != null) {
            try { p.getOutputStream().close(); } catch (Throwable ignored) {}
            try { p.destroy(); } catch (Throwable ignored) {}
        }
    }

    /** Runs a text command in the persistent root shell. Returns stdout(+stderr), or null on failure. */
    public static String exec(String cmd, long timeoutMs) {
        byte[] raw = execRaw(cmd, timeoutMs, false);
        return raw == null ? null : new String(raw, StandardCharsets.UTF_8);
    }

    /** Runs a command whose stdout is binary; the shell base64-encodes it and we decode here. */
    public static byte[] execBinary(String cmd, long timeoutMs) {
        byte[] raw = execRaw("{ " + cmd + " ; } | base64", timeoutMs, true);
        if (raw == null) return null;
        try {
            String s = new String(raw, StandardCharsets.US_ASCII).replaceAll("\\s+", "");
            return Base64.getDecoder().decode(s);
        } catch (Throwable t) {
            return null;
        }
    }

    private static byte[] execRaw(String cmd, long timeoutMs, boolean binary) {
        synchronized (LOCK) {
            if (!ensureStarted()) return null;
            final int id = SEQ.incrementAndGet();
            final String marker = MARK + id + "_";
            final ByteArrayOutputStream buf = new ByteArrayOutputStream();
            final BufferedReader rd = reader;
            final boolean[] done = {false};
            final boolean[] ok = {false};
            Thread t = new Thread(() -> {
                try {
                    String line;
                    while ((line = rd.readLine()) != null) {
                        if (line.startsWith(marker)) {
                            synchronized (buf) { ok[0] = line.substring(marker.length()).trim().startsWith("0"); }
                            break;
                        }
                        synchronized (buf) {
                            buf.write(line.getBytes(binary ? StandardCharsets.US_ASCII : StandardCharsets.UTF_8));
                            buf.write('\n');
                        }
                    }
                } catch (Throwable ignored) {
                } finally {
                    synchronized (buf) { done[0] = true; buf.notifyAll(); }
                }
            }, "GlassFP-RootShell-read");
            t.setDaemon(true);
            try {
                writer.write(cmd);
                writer.write("\n");
                writer.write("echo \"" + marker + "$?\"\n");
                writer.flush();
            } catch (Throwable e) {
                closeQuietly();
                return null;
            }
            t.start();
            long deadline = System.currentTimeMillis() + Math.max(500L, timeoutMs);
            synchronized (buf) {
                while (!done[0]) {
                    long left = deadline - System.currentTimeMillis();
                    if (left <= 0L) break;
                    try { buf.wait(left); } catch (InterruptedException e) { break; }
                }
                if (!done[0]) {
                    // Timed out: the shell may be stuck; drop it so the next call starts fresh.
                    closeQuietly();
                    return null;
                }
                byte[] data = buf.toByteArray();
                // Text commands keep their output even on non-zero exit (e.g. grep with no match),
                // matching the previous su -c behaviour. Binary reads require success.
                if (binary && !ok[0]) return null;
                return data;
            }
        }
    }
}
