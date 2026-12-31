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

    @Test
    public void animationCatalogEntriesAreValid() {
        java.util.Set<Integer> ids = new java.util.HashSet<>();
        java.util.Set<String> english = new java.util.HashSet<>();
        assertTrue(AnimationCatalog.all().size() >= 20);
        for (AnimationCatalog.Entry e : AnimationCatalog.all()) {
            assertTrue("Duplicate ID " + e.id, ids.add(e.id));
            assertNotNull(e.ru);
            assertNotNull(e.en);
            assertFalse(e.ru.trim().isEmpty());
            assertFalse(e.en.trim().isEmpty());
            assertTrue("Duplicate name " + e.en, english.add(e.en));
            assertNotNull(e.category);
            assertTrue(java.util.Arrays.asList(AnimationCatalog.Category.values()).contains(e.category));
            assertSame(e, AnimationCatalog.findById(e.id));
            assertEquals(e.ru, e.title(true));
            assertEquals(e.en, e.title(false));
        }
        int filtered = 0;
        for (AnimationCatalog.Category c : AnimationCatalog.Category.values()) {
            assertFalse(AnimationCatalog.filter(c).isEmpty());
            for (AnimationCatalog.Entry e : AnimationCatalog.filter(c)) {
                assertEquals(c, e.category);
                filtered++;
            }
        }
        assertEquals(AnimationCatalog.all().size(), filtered);
        assertEquals(AnimationCatalog.all(), AnimationCatalog.filter(null));
    }

    @Test
    public void animationCatalogPreservesIdsAndFallbacks() {
        for (int id = 0; id <= 99; id++) {
            assertTrue(AnimationCatalog.contains(id));
            assertEquals(id, AnimationCatalog.findById(id).id);
            assertEquals(id >= 11, AnimationCatalog.isNewEffect(id));
        }
        assertEquals(0, LiquidDropView.MODE_COMBO);
        assertEquals(1, LiquidDropView.MODE_FULLSCREEN);
        assertEquals(2, LiquidDropView.MODE_RIPPLE);
        assertEquals(3, LiquidDropView.MODE_PRISM);
        assertEquals(4, LiquidDropView.MODE_FIRE);
        assertEquals(5, LiquidDropView.MODE_WIND);
        assertEquals(6, LiquidDropView.MODE_GRAVITY);
        assertEquals(7, LiquidDropView.MODE_LIGHTNING);
        assertEquals(8, LiquidDropView.MODE_EMOJI);
        assertEquals(9, LiquidDropView.MODE_SPRING);
        assertEquals(10, LiquidDropView.MODE_FROST);
        for (int invalid : new int[]{-1, 100, Integer.MIN_VALUE, Integer.MAX_VALUE}) {
            assertFalse(AnimationCatalog.contains(invalid));
            assertEquals(LiquidDropView.MODE_EMOJI, AnimationCatalog.findById(invalid).id);
            assertFalse(AnimationCatalog.isFullscreen(invalid));
            assertFalse(AnimationCatalog.isNewEffect(invalid));
        }
    }

    @Test
    public void animationCatalogCategoriesAndFullscreenFlags() {
        for (AnimationCatalog.Entry e : AnimationCatalog.all()) {
            boolean expected = e.id == 1 || (e.id >= 11 && e.id <= 16) || (e.id >= 42 && e.id <= 44) || (e.id >= 50 && e.id <= 53) || (e.id >= 62 && e.id <= 71) || (e.id >= 90 && e.id <= 93) || e.id == 95 || e.id == 96 || e.id == 98;
            assertEquals("Fullscreen flag for " + e.id, expected, e.fullscreen);
            assertEquals(expected, AnimationCatalog.isFullscreen(e.id));
            AnimationCatalog.Category category = expected ? AnimationCatalog.Category.FULLSCREEN
                : ((e.id >= 17 && e.id <= 21) || (e.id >= 31 && e.id <= 41) || (e.id >= 46 && e.id <= 49) || (e.id >= 54 && e.id <= 61) || (e.id >= 80 && e.id <= 89)) ? AnimationCatalog.Category.ROM
                : AnimationCatalog.Category.CUSTOM;
            assertEquals(category, e.category);
        }
        assertEquals(31, AnimationCatalog.filter(AnimationCatalog.Category.FULLSCREEN).size());
        assertEquals(38, AnimationCatalog.filter(AnimationCatalog.Category.ROM).size());
        assertEquals(31, AnimationCatalog.filter(AnimationCatalog.Category.CUSTOM).size());
    }

    @Test
    public void animationCatalogContainsAll80AndRomFamilies() {
        assertEquals(100, AnimationCatalog.all().size());
        java.util.Set<Integer> ids = new java.util.HashSet<>();
        for (AnimationCatalog.Entry e : AnimationCatalog.all()) {
            assertTrue(ids.add(e.id));
            assertFalse(e.ru.trim().isEmpty());
            assertFalse(e.en.trim().isEmpty());
            assertNotNull(e.category);
        }
        String[] families = {"MIUI", "HyperOS", "OnePlus", "OxygenOS", "ColorOS", "Realme",
            "OriginOS", "iQOO", "HarmonyOS", "MagicOS", "One UI", "Nothing Glyph"};
        for (String family : families) {
            boolean found = false;
            for (AnimationCatalog.Entry e : AnimationCatalog.filter(AnimationCatalog.Category.ROM)) {
                if (e.en.contains(family)) found = true;
            }
            assertTrue("Missing ROM family " + family, found);
        }
        assertEquals("Sakura Petals", AnimationCatalog.findById(45).en);
        assertEquals("Simple / Minimal", AnimationCatalog.findById(30).en);
    }

    @Test
    public void animationTimingNormalAndGlobalSpeed() {
        AnimationTiming.Frame f = AnimationTiming.computeFrame(500, 1000, 1f, AnimationTiming.TAIL_NORMAL, 800);
        assertEquals(0.5f, f.progress, 0.0001f);
        assertEquals(1f, f.alpha, 0.0001f);
        assertFalse(f.finished);
        assertTrue(AnimationTiming.computeFrame(1000, 1000, 1f, 0, 800).finished);
        assertEquals(0.25f, AnimationTiming.computeFrame(500, 1000, 0.5f, 0, 800).progress, 0.0001f);
        assertFalse(AnimationTiming.computeFrame(1999, 1000, 0.5f, 0, 800).finished);
        assertTrue(AnimationTiming.computeFrame(2000, 1000, 0.5f, 0, 800).finished);
        assertEquals(0.5f, AnimationTiming.computeFrame(250, 1000, 2f, 0, 800).progress, 0.0001f);
        assertTrue(AnimationTiming.computeFrame(500, 1000, 2f, 0, 800).finished);
        assertEquals(0.5f, AnimationTiming.clampSpeed(0.1f), 0.0001f);
        assertEquals(2.5f, AnimationTiming.clampSpeed(9f), 0.0001f);
        assertEquals(1f, AnimationTiming.clampSpeed(Float.NaN), 0.0001f);
        assertEquals(0f, AnimationTiming.computeFrame(-10, 1000, 1f, 0, 800).progress, 0.0001f);
    }

    @Test
    public void animationTimingFadeOut() {
        int mode = AnimationTiming.TAIL_FADE_OUT;
        AnimationTiming.Frame before = AnimationTiming.computeFrame(799, 2000, 1f, mode, 800);
        assertEquals(1f, before.alpha, 0.0001f);
        assertEquals(1f, AnimationTiming.computeFrame(800, 2000, 1f, mode, 800).alpha, 0.0001f);
        assertEquals(0.75f, AnimationTiming.computeFrame(870, 2000, 1f, mode, 800).alpha, 0.0001f);
        AnimationTiming.Frame mid = AnimationTiming.computeFrame(940, 2000, 1f, mode, 800);
        assertEquals(0.5f, mid.alpha, 0.0001f);
        assertEquals(0.47f, mid.progress, 0.0001f);
        assertFalse(mid.finished);
        assertEquals(0.25f, AnimationTiming.computeFrame(1010, 2000, 1f, mode, 800).alpha, 0.0001f);
        AnimationTiming.Frame end = AnimationTiming.computeFrame(1080, 2000, 1f, mode, 800);
        assertEquals(0f, end.alpha, 0.0001f);
        assertTrue(end.finished);
        assertTrue(AnimationTiming.computeFrame(600, 500, 1f, mode, 800).finished);
    }

    @Test
    public void animationTimingSpeedUpTail() {
        int mode = AnimationTiming.TAIL_SPEED_UP;
        assertEquals(0.2f, AnimationTiming.computeFrame(400, 2000, 1f, mode, 800).progress, 0.0001f);
        assertEquals(0.4f, AnimationTiming.computeFrame(800, 2000, 1f, mode, 800).progress, 0.0001f);
        AnimationTiming.Frame f = AnimationTiming.computeFrame(900, 2000, 1f, mode, 800);
        assertEquals((800f + 100f * 2.8f) / 2000f, f.progress, 0.0001f);
        assertEquals(1f, f.alpha, 0.0001f);
        assertFalse(f.finished);
        float end = 800f + 1200f / 2.8f;
        assertFalse(AnimationTiming.computeFrame(end - 2f, 2000, 1f, mode, 800).finished);
        assertTrue(AnimationTiming.computeFrame(end + 2f, 2000, 1f, mode, 800).finished);
        assertEquals(300, AnimationTiming.normalizeDelay(0));
        assertEquals(2000, AnimationTiming.normalizeDelay(5000));
        assertEquals(800, AnimationTiming.normalizeDelay(820));
        assertEquals(AnimationTiming.TAIL_NORMAL, AnimationTiming.normalizeMode(99));
    }

    @Test
    public void iconPresetCatalogIsValid() {
        assertTrue(IconPresetCatalog.all().size() >= 12);
        java.util.Set<Integer> ids = new java.util.HashSet<>();
        int rom = 0, custom = 0;
        for (IconPresetCatalog.Entry e : IconPresetCatalog.all()) {
            assertTrue(ids.add(e.id));
            assertNotNull(e.ru);
            assertNotNull(e.en);
            assertFalse(e.ru.trim().isEmpty());
            assertFalse(e.en.trim().isEmpty());
            assertSame(e, IconPresetCatalog.findById(e.id));
            if (e.rom) rom++; else custom++;
        }
        assertTrue(rom >= 8);
        assertTrue(custom >= 6);
        assertSame(IconPresetCatalog.all().get(0), IconPresetCatalog.findById(-1));
        assertSame(IconPresetCatalog.all().get(0), IconPresetCatalog.findById(999));
        assertEquals(0, LiquidDropView.ICON_NONE);
        assertEquals(1, LiquidDropView.ICON_SYMBOL);
        assertEquals(2, LiquidDropView.ICON_GIF);
        assertEquals(3, LiquidDropView.ICON_PRESET);
    }

    @Test
    public void newAnimationsAndIconsAreRegistered() {
        String[] anims = {"Honor Magic Aurora", "ROG Tactical Pulse", "One UI Liquid Wave", "Pixel Material Bloom",
            "Matrix Code Burst", "Golden Supernova", "Sakura Wind", "Chromatic Portal"};
        for (int i = 0; i < anims.length; i++) {
            assertEquals(anims[i], AnimationCatalog.findById(46 + i).en);
            assertTrue(AnimationCatalog.isNewEffect(46 + i));
        }
        assertEquals(40, IconPresetCatalog.all().size());
        for (int id = 0; id < 20; id++) assertEquals(id, IconPresetCatalog.findById(id).id);
        String[] icons = {"Pixel Obsidian", "One UI Midnight", "HyperOS Onyx", "OnePlus McLaren", "Nothing Dot Black",
            "Nothing Dot White", "Leica Ultra Gold", "Touch ID Crimson", "Arc Reactor", "Crimson Iris", "Tactical HUD",
            "Volt Bolt", "Hex Matrix", "Neon Visor", "Midnight Moon", "Diamond Prism", "Sakura Blossom", "Atomic Orbit",
            "Yin-Yang", "Polaris Star"};
        for (int i = 0; i < icons.length; i++) assertEquals(icons[i], IconPresetCatalog.findById(i).en);
        int[] cats = new int[3];
        for (IconPresetCatalog.Entry e : IconPresetCatalog.all()) cats[e.category]++;
        assertEquals(18, cats[IconPresetCatalog.CAT_ROM]);
        assertEquals(11, cats[IconPresetCatalog.CAT_GAMING]);
        assertEquals(11, cats[IconPresetCatalog.CAT_ART]);
        String src = ExtraAnimationShader.SOURCE;
        for (int m = 11; m <= 99; m++) assertTrue("shader mode " + m, src.contains("m == " + m + ")"));
    }

    @Test
    public void eightyAnimationsAreUniqueAndShaderIsFlat() {
        assertEquals(100, AnimationCatalog.all().size());
        java.util.Set<Integer> ids = new java.util.HashSet<>();
        java.util.Set<String> names = new java.util.HashSet<>();
        for (AnimationCatalog.Entry e : AnimationCatalog.all()) {
            assertTrue(ids.add(e.id));
            assertTrue(names.add(e.en));
        }
        for (int id = 0; id < 100; id++) assertTrue(ids.contains(id));
        String[] added = {"HyperOS Prism", "OxygenOS Nitro", "Nothing Glyph", "ColorOS Jade", "OriginOS Crystal",
            "HarmonyOS Halo Wave", "RedMagic Reactor", "Xperia Zen", "Solar Eclipse Corona", "Nebula Burst", "Ice Shatter",
            "Molten Ring", "Ocean Biolume", "Laser Grid", "Prism Shockwave", "Quantum Tunnel", "Phoenix Flame",
            "Emerald Vortex", "Hex Shield", "Audio Pulse", "Starburst Nova", "Liquid Mercury", "Cyber Crosshair",
            "Moonlight Mist", "Plasma Arcs", "Glass Pop"};
        assertEquals(26, added.length);
        for (int i = 0; i < added.length; i++) assertEquals(added[i], AnimationCatalog.findById(54 + i).en);
        String src = ExtraAnimationShader.SOURCE;
        assertFalse(src.contains("else if"));
        for (int m = 11; m <= 99; m++) assertTrue("shader mode " + m, src.contains("if (m == " + m + ")"));
        assertTrue(src.contains("(m >= 62 && m <= 71)"));
    }

    @Test
    public void opaqueIconCatalogHasSixteenIconsAndFallback() {
        assertEquals(40, IconPresetCatalog.all().size());
        java.util.Set<Integer> ids = new java.util.HashSet<>();
        for (IconPresetCatalog.Entry e : IconPresetCatalog.all()) assertTrue(ids.add(e.id));
        for (int id = 0; id < 20; id++) assertTrue(ids.contains(id));
        for (int bad : new int[]{40, 41, 45, 47, 48, -1, 999, Integer.MAX_VALUE, Integer.MIN_VALUE}) {
            assertEquals(0, IconPresetCatalog.normalizeId(bad));
            assertEquals(0, IconPresetCatalog.findById(bad).id);
        }
        assertEquals(40, IconPresetCatalog.Renderer.BASE.length);
        for (int c : IconPresetCatalog.Renderer.BASE) {
            assertEquals("opaque base", 0xFF, (c >>> 24) & 0xFF);
        }
        assertTrue(IconPresetCatalog.DISC_RADIUS >= 0.98f);
        String icons = readSource("IconPresetCatalog.java");
        assertTrue(icons.contains("c.drawCircle(0f, 0f, DISC_RADIUS, paint);"));
    }


    @Test
    public void hundredAnimationsAreUniqueAndShaderIsFlat() {
        assertEquals(100, AnimationCatalog.all().size());
        java.util.Set<Integer> ids = new java.util.HashSet<>();
        java.util.Set<String> names = new java.util.HashSet<>();
        java.util.Set<String> ruNames = new java.util.HashSet<>();
        for (AnimationCatalog.Entry e : AnimationCatalog.all()) {
            assertTrue(ids.add(e.id));
            assertTrue("Duplicate name " + e.en, names.add(e.en));
            assertTrue("Duplicate RU name " + e.ru, ruNames.add(e.ru));
        }
        for (int id = 0; id < 100; id++) assertTrue(ids.contains(id));
        String[] added = {"Flyme Halo", "Nubia Starwave", "Hello UI Ripple", "Nothing Matrix 3", "Pixel Tensor Glow",
            "S25 Sonic Ring", "Leica Lens Flare", "OnePlus Glacial", "iQOO Monster Bolt", "POCO Hyper Surge",
            "Sakura Moonburst", "Cyber Glitch Rip", "Aurora Curtain", "Event Horizon", "Electric Lotus",
            "Retro CRT Scan", "Stained Glass", "Neon Origami", "Meteor Shower", "Biolume Pulse"};
        assertEquals(20, added.length);
        for (int i = 0; i < added.length; i++) {
            AnimationCatalog.Entry e = AnimationCatalog.findById(80 + i);
            assertEquals(added[i], e.en);
            AnimationCatalog.Category expected = i < 10 ? AnimationCatalog.Category.ROM
                : (e.fullscreen ? AnimationCatalog.Category.FULLSCREEN : AnimationCatalog.Category.CUSTOM);
            assertEquals(expected, e.category);
        }
        for (int id : new int[]{90, 91, 92, 93, 95, 96, 98}) assertTrue("fullscreen " + id, AnimationCatalog.isFullscreen(id));
        for (int id : new int[]{94, 97, 99}) assertFalse("local " + id, AnimationCatalog.isFullscreen(id));
        String src = ExtraAnimationShader.SOURCE;
        assertFalse(src.contains("else if"));
        for (int m = 11; m <= 99; m++) assertTrue("shader mode " + m, src.contains("if (m == " + m + ")"));
        assertTrue(src.contains("(m >= 90 && m <= 93)"));
    }

    @Test
    public void diverseOpaqueIconCatalogHasTwentyIcons() {
        assertEquals(40, IconPresetCatalog.all().size());
        assertEquals(40, IconPresetCatalog.COUNT);
        String[] icons = {"Pixel Obsidian", "One UI Midnight", "HyperOS Onyx", "OnePlus McLaren", "Nothing Dot Black",
            "Nothing Dot White", "Leica Ultra Gold", "Touch ID Crimson", "Arc Reactor", "Crimson Iris", "Tactical HUD",
            "Volt Bolt", "Hex Matrix", "Neon Visor", "Midnight Moon", "Diamond Prism", "Sakura Blossom", "Atomic Orbit",
            "Yin-Yang", "Polaris Star"};
        java.util.Set<String> names = new java.util.HashSet<>();
        for (int i = 0; i < icons.length; i++) {
            assertEquals(icons[i], IconPresetCatalog.findById(i).en);
            assertTrue(names.add(icons[i]));
        }
        int[] cats = new int[3];
        for (IconPresetCatalog.Entry e : IconPresetCatalog.all()) cats[e.category]++;
        assertEquals(18, cats[IconPresetCatalog.CAT_ROM]);
        assertEquals(11, cats[IconPresetCatalog.CAT_GAMING]);
        assertEquals(11, cats[IconPresetCatalog.CAT_ART]);
        for (int bad : new int[]{40, 41, 47, 48, -1, 999, Integer.MAX_VALUE, Integer.MIN_VALUE}) {
            assertEquals(0, IconPresetCatalog.normalizeId(bad));
        }
        assertEquals(40, IconPresetCatalog.Renderer.BASE.length);
        for (int c : IconPresetCatalog.Renderer.BASE) assertEquals("opaque base", 0xFF, (c >>> 24) & 0xFF);
        String iconsSrc = readSource("IconPresetCatalog.java");
        assertTrue(iconsSrc.contains("c.drawCircle(0f, 0f, DISC_RADIUS, paint);"));
        for (int id = 0; id < 39; id++) assertTrue("case " + id, iconsSrc.contains("case " + id + ":"));
    }

    @Test
    public void emojiAnimationSettingsRowIsContextual() {
        String main = readSource("MainActivity.java");
        assertTrue(main.contains("emojiSettingsRow = HomeUi.heroRow("));
        assertTrue(main.contains("tr(\"Настройка анимации\", \"Animation settings\")"));
        assertTrue(main.contains("emojiSettingsRow.setVisibility(animMode == LiquidDropView.MODE_EMOJI ? View.VISIBLE : View.GONE)"));
        assertTrue(main.contains("emojiSettingsRow.setOnClickListener(v -> showEmojiBurstDialog())"));
        int icon = main.indexOf("iconSubtitle = iconSub[0];");
        int emoji = main.indexOf("emojiSettingsRow = HomeUi.heroRow(");
        int tiles = main.indexOf("HomeUi.tile(this, \"⌖\"");
        assertTrue(icon > 0 && emoji > icon && tiles > emoji);
        assertFalse(main.contains("Configure emoji particles"));
        assertTrue(main.contains("emoji_burst_set"));
        assertTrue(main.contains("emoji_trail"));
        for (String preset : new String[]{"👻 ✨ ✦ 💫 🫧", "🔥 ⚡ 💥 ✨", "🌸 🦋 ✨ 💗", "❄️ 💎 ✦ 🩵", "💀 👾 ⚡ 🟣"}) {
            assertTrue("preset " + preset, main.contains(preset));
        }
        assertTrue(main.contains("tr(\"Вихрь\", \"Vortex\")"));
        assertTrue(main.contains("tr(\"Вверх\", \"Rise\")"));
    }

    private static String readSource(String name) {
        java.io.File f = new java.io.File("src/main/java/com/custom/glassfp/" + name);
        if (!f.exists()) f = new java.io.File("app/src/main/java/com/custom/glassfp/" + name);
        try {
            return new String(java.nio.file.Files.readAllBytes(f.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    @Test
    public void hybridIsDefaultTriggerMode() {
        assertEquals(PrefsHelper.TRIGGER_HYBRID, PrefsHelper.DEFAULT_TRIGGER_MODE);
        assertEquals(PrefsHelper.TRIGGER_HYBRID, PrefsHelper.normalizeTriggerMode(PrefsHelper.DEFAULT_TRIGGER_MODE));
        assertEquals(PrefsHelper.TRIGGER_UDFPS_ONLY, PrefsHelper.normalizeTriggerMode(PrefsHelper.TRIGGER_UDFPS_ONLY));
        assertEquals(PrefsHelper.TRIGGER_HYBRID, PrefsHelper.normalizeTriggerMode(PrefsHelper.TRIGGER_HYBRID));
        assertEquals(PrefsHelper.TRIGGER_HYBRID, PrefsHelper.normalizeTriggerMode(99));
    }

    @Test
    public void uiClickGuardDebouncesRapidTaps() {
        UiClickGuard guard = new UiClickGuard(350L);
        assertTrue(guard.allow(1000L));
        assertFalse(guard.allow(1000L));
        assertFalse(guard.allow(1200L));
        assertFalse(guard.allow(1349L));
        assertTrue(guard.allow(1350L));
        assertFalse(guard.allow(1500L));
        guard.reset();
        assertTrue(guard.allow(1500L));
    }

    @Test
    public void emojiBitmapCacheQuantizesBucketsAndKeys() {
        assertEquals(48, EmojiBitmapCache.bucketSizePx(0f));
        assertEquals(48, EmojiBitmapCache.bucketSizePx(-10f));
        assertEquals(48, EmojiBitmapCache.bucketSizePx(Float.NaN));
        assertEquals(48, EmojiBitmapCache.bucketSizePx(30f));
        assertEquals(64, EmojiBitmapCache.bucketSizePx(60f));
        assertEquals(96, EmojiBitmapCache.bucketSizePx(95f));
        assertEquals(160, EmojiBitmapCache.bucketSizePx(240f));
        assertEquals("👻@96", EmojiBitmapCache.cacheKey("👻", 96));
        assertNotEquals(
            EmojiBitmapCache.cacheKey("👻", 64),
            EmojiBitmapCache.cacheKey("👻", 96)
        );
        assertNotEquals(
            EmojiBitmapCache.cacheKey("👻", 96),
            EmojiBitmapCache.cacheKey("✨", 96)
        );
    }

    @Test
    public void extraShaderSourceForModeIsCompactAndComplete() {
        assertTrue(ExtraAnimationShader.parsedModeCount() >= 89);
        String single = ExtraAnimationShader.sourceForMode(11);
        assertTrue(single.contains("if (m == 11)"));
        assertFalse(single.contains("if (m == 12)"));
        assertTrue(single.length() < ExtraAnimationShader.SOURCE.length() / 10);
    }

    @Test
    public void standbyOverlayPersistsAcrossScreenOffAndDestroysAfterUnlock() throws Exception {
        // Pure policy rules
        assertTrue(StandbyOverlayPolicy.shouldKeepStandbyOnScreenOff(true));
        assertFalse(StandbyOverlayPolicy.shouldKeepStandbyOnScreenOff(false));
        assertFalse(StandbyOverlayPolicy.shouldDestroyOnAnimationDone(true));
        assertTrue(StandbyOverlayPolicy.shouldDestroyOnAnimationDone(false));
        assertFalse(StandbyOverlayPolicy.shouldDestroyOnUnlock(true));
        assertTrue(StandbyOverlayPolicy.shouldDestroyOnUnlock(false));
        assertTrue(StandbyOverlayPolicy.canPrepareStandby(true, true, false));
        assertFalse(StandbyOverlayPolicy.canPrepareStandby(true, false, false));
        assertFalse(StandbyOverlayPolicy.canPrepareStandby(true, true, true));

        // Regression check on TouchDetectorOverlayService screen-off lifecycle
        java.io.File src = new java.io.File("src/main/java/com/custom/glassfp/TouchDetectorOverlayService.java");
        if (!src.exists()) src = new java.io.File("app/src/main/java/com/custom/glassfp/TouchDetectorOverlayService.java");
        String service = new String(java.nio.file.Files.readAllBytes(src.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        int offIdx = service.indexOf("case Intent.ACTION_SCREEN_OFF:");
        int userPresentIdx = service.indexOf("case Intent.ACTION_USER_PRESENT:", offIdx);
        assertTrue(offIdx > 0 && userPresentIdx > offIdx);
        String offBlock = service.substring(offIdx, userPresentIdx);
        assertFalse("Screen-off must not destroy standby overlay while locked", offBlock.contains("destroyOverlay"));
        assertFalse("Screen-off must not kill & respawn already-running readers", offBlock.contains("restartMonitor"));
        assertTrue("Screen-off must prepare/keep standby overlay", offBlock.contains("prepareStandbyOverlay(true)"));
        assertTrue("Screen-off must ensure monitors stay running", offBlock.contains("startMonitor()"));
    }

    @Test
    public void perfStatsSummaryLogsOverlapFlag() throws Exception {
        java.io.File src = new java.io.File("src/main/java/com/custom/glassfp/PerfStats.java");
        if (!src.exists()) src = new java.io.File("app/src/main/java/com/custom/glassfp/PerfStats.java");
        String perf = new String(java.nio.file.Files.readAllBytes(src.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(perf.contains("overlap=%s"));
    }

    @Test
    public void wallpaperRefreshPolicyBlocksScreenOnTriggerAndActiveAnim() throws Exception {
        assertFalse(WallpaperRefreshPolicy.shouldExtractOnScreenOn());
        assertFalse(WallpaperRefreshPolicy.shouldExtractOnTrigger());
        assertFalse(WallpaperRefreshPolicy.shouldExtractNow(true, false, 5_000L));
        assertFalse(WallpaperRefreshPolicy.shouldExtractNow(false, true, 5_000L));
        assertFalse(WallpaperRefreshPolicy.shouldExtractNow(false, false, 1_499L));
        assertTrue(WallpaperRefreshPolicy.shouldExtractNow(false, false, 1_500L));
        assertTrue(WallpaperRefreshPolicy.isStampUnchanged("p|100|200", "p|100|200", true));
        assertFalse(WallpaperRefreshPolicy.isStampUnchanged("p|100|200", "p|100|200", false));
        assertFalse(WallpaperRefreshPolicy.isStampUnchanged("p|100|200", "p|101|200", true));
        assertFalse(WallpaperRefreshPolicy.isStampUnchanged("", "p|100|200", true));

        // Regression check: ACTION_SCREEN_ON must not schedule or run wallpaper extraction
        java.io.File src = new java.io.File("src/main/java/com/custom/glassfp/TouchDetectorOverlayService.java");
        if (!src.exists()) src = new java.io.File("app/src/main/java/com/custom/glassfp/TouchDetectorOverlayService.java");
        String service = new String(java.nio.file.Files.readAllBytes(src.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        int onIdx = service.indexOf("case Intent.ACTION_SCREEN_ON:");
        int offIdx = service.indexOf("case Intent.ACTION_SCREEN_OFF:", onIdx);
        assertTrue(onIdx > 0 && offIdx > onIdx);
        String onBlock = service.substring(onIdx, offIdx);
        assertFalse("ACTION_SCREEN_ON must not extract wallpaper", onBlock.contains("Wallpaper"));
    }

    @Test
    public void shaderBoundsRadiusCoversEveryNonFullscreenModeAndUnboundedForFullscreen() {
        for (AnimationCatalog.Entry e : AnimationCatalog.all()) {
            float r = LiquidDropView.shaderBoundsRadiusPx(e.id, 436.8f, 135.2f);
            if (AnimationCatalog.isFullscreen(e.id)) {
                assertTrue("Fullscreen mode " + e.id + " must be unbounded", Float.isInfinite(r));
            } else {
                // Must comfortably exceed the AGSL edgeSafety cutoff (1.08 * localMaxRadius)
                assertTrue("Non-fullscreen mode " + e.id + " margin too tight: " + r, r >= 436.8f * 1.35f);
            }
        }
    }
}
