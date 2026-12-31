package com.custom.glassfp;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.Assert.*;

public class PersistentReaderLifecycleTest {

    private static String src(String name) throws Exception {
        File f = new File("src/main/java/com/custom/glassfp/" + name);
        if (!f.exists()) f = new File("app/src/main/java/com/custom/glassfp/" + name);
        return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
    }

    private static String method(String src, String signature) {
        int i = src.indexOf(signature);
        assertTrue("missing " + signature, i >= 0);
        int depth = 0;
        int j = src.indexOf('{', i);
        for (int k = j; k < src.length(); k++) {
            char c = src.charAt(k);
            if (c == '{') depth++;
            if (c == '}') {
                depth--;
                if (depth == 0) return src.substring(i, k + 1);
            }
        }
        fail("unclosed " + signature);
        return "";
    }

    @Test public void readersAreNeverStoppedOnUnlockScreenOffOrScreenOn() throws Exception {
        String svc = src("TouchDetectorOverlayService.java");
        // Real stops only in the stop helpers and in unbind/destroy.
        Matcher m = Pattern.compile("stopMonitor\\(\\)|stopTouchMonitor\\(\\)|stopUdfps\\(\\)").matcher(svc);
        int calls = 0;
        while (m.find()) calls++;
        // 3 declarations + stopMonitor body calling the two helpers + unbind + destroy = 7
        assertEquals(svc, 7, calls);
        assertTrue(method(svc, "public boolean onUnbind(").contains("stopMonitor()"));
        assertTrue(method(svc, "public void onDestroy()").contains("stopMonitor()"));
        assertFalse(method(svc, "private void onUnlocked()").contains("stopMonitor"));
        assertFalse(method(svc, "private void syncMonitor(").contains("stopMonitor"));
        assertFalse(method(svc, "private void onAnimationDone(").contains("stopMonitor"));
        assertTrue(method(svc, "private void syncMonitor(").contains("startMonitor()"));
    }

    @Test public void policyKeepsReadersForServiceLifetime() {
        assertFalse(PersistentReaderPolicy.shouldStopReaders(false));
        assertTrue(PersistentReaderPolicy.shouldStopReaders(true));
    }

    @Test public void unlockedEventsAreDroppedButLateAuthStillDelivered() {
        assertTrue(PersistentReaderPolicy.acceptRawTouch(true));
        assertFalse(PersistentReaderPolicy.acceptRawTouch(false));
        assertTrue(PersistentReaderPolicy.acceptUdfps(true, false));
        assertFalse(PersistentReaderPolicy.acceptUdfps(false, false));
        assertTrue(PersistentReaderPolicy.acceptUdfps(false, true));
    }

    @Test public void deadReaderRestartsWithCappedBackoff() throws Exception {
        assertEquals(1500L, PersistentReaderPolicy.restartBackoffMs(1));
        assertEquals(3000L, PersistentReaderPolicy.restartBackoffMs(2));
        assertEquals(PersistentReaderPolicy.BACKOFF_MAX_MS, PersistentReaderPolicy.restartBackoffMs(100));
        String touch = src("RootTouchMonitor.java");
        String loop = method(touch, "private void runLoop()");
        assertTrue(loop.contains("while (running) {"));
        assertFalse(loop.contains("MAX_RESTARTS"));
        assertTrue(loop.contains("restartBackoffMs"));
        String udfps = method(src("UdfpsSensorMonitor.java"), "private void runLoop()");
        assertTrue(udfps.contains("while (running) {"));
        assertFalse(udfps.contains("failures <= 4"));
        assertTrue(udfps.contains("restartBackoffMs"));
    }

    @Test public void unlockedDropHappensBeforeParsingAndWithoutMainThreadPosts() throws Exception {
        String loop = method(src("RootTouchMonitor.java"), "private void runLoop()");
        int drop = loop.indexOf("if (!acc) {");
        int decode = loop.indexOf("decodeInputEvent(");
        assertTrue(drop > 0 && decode > drop);
        String udfps = method(src("UdfpsSensorMonitor.java"), "private void runLoop()");
        int gate = udfps.indexOf("if (!accepting) {");
        int classify = udfps.indexOf("classifyLine(line)");
        assertTrue(gate > 0 && classify > gate);
    }

    @Test public void noExtraSuKillSessionsAndOneOffRootWorkUsesPersistentShell() throws Exception {
        String touch = src("RootTouchMonitor.java");
        String udfps = src("UdfpsSensorMonitor.java");
        assertFalse(touch.contains("killCatProcess"));
        assertEquals(1, count(touch, "\"su\""));
        assertEquals(1, count(udfps, "\"su\""));
        assertFalse(src("WallpaperExtractor.java").contains("\"su\""));
        assertFalse(src("MainActivity.java").contains("\"su\""));
        assertFalse(src("UdfpsLocator.java").contains("\"su\""));
        assertEquals(1, count(src("RootShell.java"), "\"su\""));
    }

    @Test public void rawReaderWrapperExitsWhenStdinCloses() throws Exception {
        // Same wrapper shape, but cat reads a fifo that never delivers data, like an idle touchscreen.
        File dir = Files.createTempDirectory("fp-reader").toFile();
        File fifo = new File(dir, "events");
        Process mk = new ProcessBuilder("mkfifo", fifo.getAbsolutePath()).start();
        assertEquals(0, mk.waitFor());
        String cmd = RootTouchMonitor.monitorCommand(fifo.getAbsolutePath());
        Process p = new ProcessBuilder("sh", "-c", cmd).start();
        Thread.sleep(400);
        assertTrue("wrapper should stay alive while stdin is open", p.isAlive());
        p.getOutputStream().close();
        boolean exited = p.waitFor(4, java.util.concurrent.TimeUnit.SECONDS);
        assertTrue("wrapper must exit after stdin EOF", exited);
        // No cat child left behind.
        Process pg = new ProcessBuilder("pgrep", "-f", "cat " + fifo.getAbsolutePath()).start();
        String out = new String(pg.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
        pg.waitFor();
        assertEquals("", out);
    }

    @Test public void udfpsReaderKeepsTimeFilterSoOldLinesAreNotReplayed() throws Exception {
        String cmd = UdfpsSensorMonitor.monitorCommand();
        assertTrue(cmd.contains("logcat -T $T.000"));
        assertTrue(cmd.contains("read -r _ <&3"));
    }

    @Test public void emojiRingUsesBlurredWallpaperAndOriginalRingShape() throws Exception {
        String v = src("LiquidDropView.java");
        assertTrue(v.contains("uBgSoft.eval(localCoord + uScreenOffset + shift)"));
        assertTrue(v.contains("uLocalMaxRadius * 0.92"));
        assertTrue(v.contains("uStartRadius * 0.95, uStartRadius * 0.65"));
        assertFalse(v.contains("uLocalMaxRadius * 0.84"));
    }

    private static int count(String s, String needle) {
        int n = 0, i = 0;
        while ((i = s.indexOf(needle, i)) >= 0) { n++; i += needle.length(); }
        return n;
    }
}
