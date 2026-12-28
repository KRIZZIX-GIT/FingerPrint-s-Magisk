package com.custom.glassfp;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import static org.junit.Assert.*;

public class MagiskEditionTest {
    private static final String FULL = "com.custom.glassfp/com.custom.glassfp.TouchDetectorOverlayService";
    private static final String SHORT = "com.custom.glassfp/.TouchDetectorOverlayService";

    @Test public void detectsAospPixelAndLineageRoms() {
        assertEquals(DeviceCompatProfile.RomFamily.EVOLUTION_X, DeviceCompatProfile.classify("Google", "google", "BP2A", "google/shiba", "10.0", "", "", "23.0"));
        assertEquals(DeviceCompatProfile.RomFamily.PIXEL, DeviceCompatProfile.classify("Google", "google", "BP2A", "google/shiba/shiba:16", "", "", "", ""));
        assertEquals(DeviceCompatProfile.RomFamily.LINEAGE_OS, DeviceCompatProfile.classify("Google", "google", "", "", "", "", "", "23.0-2026"));
        assertEquals(DeviceCompatProfile.RomFamily.CRDROID, DeviceCompatProfile.classify("Xiaomi", "Xiaomi", "", "", "", "12.0", "", "23.0"));
        assertEquals(DeviceCompatProfile.RomFamily.PIXELOS, DeviceCompatProfile.classify("Google", "google", "", "", "", "", "16", ""));
        assertEquals(DeviceCompatProfile.RomFamily.AOSP, DeviceCompatProfile.classify(null, null, null, null, null, null, null, null));
        assertTrue(new DeviceCompatProfile(35, DeviceCompatProfile.RomFamily.AOSP).isTargetedAndroid());
        assertTrue(new DeviceCompatProfile(38, DeviceCompatProfile.RomFamily.AOSP).isTargetedAndroid());
        assertFalse(new DeviceCompatProfile(34, DeviceCompatProfile.RomFamily.AOSP).isTargetedAndroid());
    }

    @Test
    public void rootPathSelectionPrefersLock() {
        List<String> c = WallpaperExtractor.rootCandidates(10);
        assertEquals("/data/system/users/10/wallpaper_lock", c.get(0));
        assertTrue(c.contains("/data/system/users/0/wallpaper"));
        assertEquals("/data/system/users/10/wallpaper",
            WallpaperExtractor.selectRootPath(c, "/data/system/users/10/wallpaper\n/data/system/users/0/wallpaper_lock\n"));
        assertEquals("/data/system/users/0/wallpaper_lock",
            WallpaperExtractor.selectRootPath(c, "/data/system/users/0/wallpaper_lock\n"));
        assertNull(WallpaperExtractor.selectRootPath(c, ""));
        List<String> c0 = WallpaperExtractor.rootCandidates(0);
        assertEquals(4, c0.size());
    }

    @Test
    public void centerCropMath() {
        // Pixel 8 lock wallpaper 2373x2640 -> 1080x2400
        int[] r = WallpaperExtractor.centerCropRect(2373, 2640, 1080, 2400);
        float aspect = (float) (r[2] - r[0]) / (r[3] - r[1]);
        assertEquals(1080f / 2400f, aspect, 0.002f);
        assertEquals((2373 - (r[2] - r[0])) / 2, r[0]);
        assertEquals(0, r[1]);

        int[] wide = WallpaperExtractor.centerCropRect(4000, 2000, 1000, 2000);
        assertArrayEquals(new int[]{1500, 0, 2500, 2000}, wide);

        assertArrayEquals(new int[]{0, 0, 1080, 2400}, WallpaperExtractor.centerCropRect(1080, 2400, 1080, 2400));
    }


    @Test public void onlyActiveCredentialInputBlocks() {
        assertFalse(TouchDetectorOverlayService.isCredentialClick("KeyguardIndicationTextView", "Keyguard"));
        assertFalse(TouchDetectorOverlayService.isCredentialClick("UdfpsKeyOverlay", "Fingerprint sensor"));
        assertTrue(TouchDetectorOverlayService.isCredentialClick("com.android.keyguard.NumPadKey", "5"));
        assertTrue(TouchDetectorOverlayService.isCredentialClick("PasswordTextView", ""));
        assertTrue(TouchDetectorOverlayService.isFailedFingerprintMessage("TextView", "", "Fingerprint not recognized"));
        assertTrue(TouchDetectorOverlayService.isFailedFingerprintMessage("TextView", "", "Отпечаток не распознан"));
    }

    @Test public void calibrationBounds() {
        assertEquals(540, MainActivity.centerX(1080));
        assertEquals(100, MainActivity.clamp(20, 100, 600));
        assertEquals(600, MainActivity.clamp(900, 100, 600));
        assertEquals(78.75f, PrefsHelper.computeScannerHitRadiusPx(2.625f), 0.01f);
    }

    private static File moduleDir() {
        File f = new File("../magisk-module");
        if (!f.isDirectory()) f = new File("magisk-module");
        assertTrue("magisk-module directory missing", f.isDirectory());
        return f.getAbsoluteFile();
    }

    private static String run(String... cmd) throws Exception {
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        int code = p.waitFor();
        assertEquals(out, 0, code);
        return out.trim();
    }

    private static String shell(String body) throws Exception {
        String dir = moduleDir().getAbsolutePath();
        String script = "FINGERPRINTS_SOURCE_ONLY=1; . '" + dir + "/service.sh'; " + body;
        return run("sh", "-c", script);
    }

    @Test public void moduleScriptsHaveValidPosixSyntax() throws Exception {
        for (String f : new String[]{"service.sh", "uninstall.sh", "customize.sh", "META-INF/com/google/android/update-binary"}) {
            run("sh", "-n", new File(moduleDir(), f).getAbsolutePath());
        }
        run("sh", "-n", "-c", "exit 0");
        String monitor = RootTouchMonitor.monitorCommand("/dev/input/event2");
        File tmp = File.createTempFile("monitor", ".sh");
        try {
            Files.write(tmp.toPath(), monitor.getBytes(StandardCharsets.UTF_8));
            run("sh", "-n", tmp.getAbsolutePath());
        } finally {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
        }
    }

    @Test public void serviceListAppendAndRemove() throws Exception {
        assertEquals(FULL, shell("add_service ''"));
        assertEquals(FULL, shell("add_service null"));
        assertEquals("a/.One:b/.Two:" + FULL, shell("add_service 'a/.One:b/.Two'"));
        assertEquals("a/.One:" + FULL, shell("add_service 'a/.One:" + FULL + "'"));
        assertEquals(SHORT + ":b/.Two", shell("add_service '" + SHORT + ":b/.Two'"));
        assertEquals("a/.One:b/.Two", shell("remove_service 'a/.One:" + FULL + ":b/.Two'"));
        assertEquals("a/.One", shell("remove_service '" + SHORT + ":a/.One'"));
        assertEquals("", shell("remove_service '" + FULL + "'"));
        assertEquals("no", shell("if has_service 'com.custom.glassfp/.Other'; then echo yes; else echo no; fi"));
    }

    @Test public void ensureServiceAndUninstallUseSettingsSafely() throws Exception {
        File dir = Files.createTempDirectory("fp-settings").toFile();
        File state = new File(dir, "services");
        File enabled = new File(dir, "enabled");
        try {
            writeMock(dir, "settings",
                "shift 2\n"
                + "op=$1; key=$3\n"
                + "if [ \"$key\" = enabled_accessibility_services ]; then f='" + state + "'; else f='" + enabled + "'; fi\n"
                + "case $op in\n"
                + "get) if [ -s \"$f\" ]; then cat \"$f\"; else echo null; fi;;\n"
                + "put) printf '%s\\n' \"$4\" > \"$f\";;\n"
                + "delete) : > \"$f\";;\n"
                + "esac\n");
            writeMock(dir, "am", "echo 0\n");
            writeMock(dir, "pm", "echo 'UserInfo{0:Owner:4c13} running'\necho 'UserInfo{10:Work:30} running'\n");
            writeMock(dir, "dumpsys", "exit 0\n");

            Files.write(state.toPath(), "a/.One:b/.Two\n".getBytes(StandardCharsets.UTF_8));
            String path = "export PATH='" + dir.getAbsolutePath() + "':$PATH; ";
            shell(path + "LOG='" + new File(dir, "log") + "'; ensure_service; ensure_service");
            assertEquals("a/.One:b/.Two:" + FULL, read(state));
            assertEquals("1", read(enabled));

            run("sh", "-c", path + "sh '" + new File(moduleDir(), "uninstall.sh").getAbsolutePath() + "'");
            assertEquals("a/.One:b/.Two", read(state));

            Files.write(state.toPath(), (SHORT + "\n").getBytes(StandardCharsets.UTF_8));
            run("sh", "-c", path + "sh '" + new File(moduleDir(), "uninstall.sh").getAbsolutePath() + "'");
            assertEquals("", read(state));
        } finally {
            File[] files = dir.listFiles();
            if (files != null) for (File f : files) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
            //noinspection ResultOfMethodCallIgnored
            dir.delete();
        }
    }

    private static void writeMock(File dir, String name, String body) throws Exception {
        File f = new File(dir, name);
        Files.write(f.toPath(), ("#!/bin/sh\n" + body).getBytes(StandardCharsets.UTF_8));
        assertTrue(f.setExecutable(true));
    }

    private static String read(File f) throws Exception {
        return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).trim();
    }
}
