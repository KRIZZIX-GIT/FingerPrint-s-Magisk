
package com.custom.glassfp;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static org.junit.Assert.*;

public class FinalReleaseHardeningTest {

    private static String read(String path) throws Exception {
        File f = new File(path);
        if (!f.exists()) f = new File("../" + path);
        if (!f.exists() && path.startsWith("app/")) f = new File(path.substring(4));
        return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
    }

    @Test public void releaseBuildStripsAndroidLogCalls() throws Exception {
        String gradle = read("app/build.gradle.kts");
        assertTrue(gradle.contains("isMinifyEnabled = true"));
        String rules = read("app/proguard-rules.pro");
        assertTrue(rules.contains("-assumenosideeffects class android.util.Log"));
        for (String m : new String[]{"v(...)", "d(...)", "i(...)", "w(...)", "e(...)", "println(", "isLoggable("}) {
            assertTrue(m, rules.contains(m));
        }
        File apk = new File("build/outputs/apk/release/app-release.apk");
        if (!apk.exists()) apk = new File("app/build/outputs/apk/release/app-release.apk");
        if (!apk.exists()) return; // release APK not built in this invocation
        try (ZipFile z = new ZipFile(apk)) {
            ZipEntry e = z.getEntry("classes.dex");
            assertNotNull(e);
            byte[] dex = z.getInputStream(e).readAllBytes();
            String s = new String(dex, StandardCharsets.ISO_8859_1);
            // The type descriptor may stay in the dex string table; what matters is that no
            // invoke targets android.util.Log. Check with dexdump method references.
            File tmp = File.createTempFile("release", ".dex");
            Files.write(tmp.toPath(), dex);
            String dexdump = null;
            for (String c : new String[]{"/workspace/android-sdk/build-tools/34.0.0/dexdump", "dexdump"}) {
                if (new File(c).exists()) { dexdump = c; break; }
            }
            if (dexdump != null) {
                Process p = new ProcessBuilder(dexdump, tmp.getAbsolutePath()).redirectErrorStream(true).start();
                String dump = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
                p.waitFor();
                assertFalse("release dex must not call android.util.Log", dump.contains("Landroid/util/Log;."));
            }
            tmp.delete();
            assertFalse(s.contains("root-exec"));
            assertFalse(s.contains("GlassFP-Perf"));
            assertFalse(s.contains("GlassFP-Trigger"));
        }
    }

    @Test public void moduleScriptsDoNotWriteLogFiles() throws Exception {
        String svc = read("magisk-module/service.sh");
        assertFalse(svc.contains("fingerprints_root.log"));
        assertFalse(svc.contains("logger"));
    }

    @Test public void overlayIsHiddenNotRemovedAfterUnlock() throws Exception {
        String s = read("app/src/main/java/com/custom/glassfp/TouchDetectorOverlayService.java");
        assertTrue(s.contains("private void hideOverlayForReuse(String reason)"));
        assertTrue(s.contains("hideOverlayForReuse(\"animation-done\")"));
        assertTrue(s.contains("hideOverlayForReuse(\"unlock-no-recent-touch\")"));
        assertTrue(s.contains("destroyOverlay(\"unbind\")"));
        assertTrue(s.contains("destroyOverlay(\"service-destroy\")"));
    }

    @Test public void overlayAndShaderPathsHaveFallbacks() throws Exception {
        String svc = read("app/src/main/java/com/custom/glassfp/TouchDetectorOverlayService.java");
        int add = svc.indexOf("wm.addView(view, params);");
        assertTrue(add > 0);
        String prep = svc.substring(svc.indexOf("private void prepareStandbyOverlay"), add + 200);
        assertTrue(prep.contains("catch (Throwable"));
        String view = read("app/src/main/java/com/custom/glassfp/LiquidDropView.java");
        assertTrue(view.contains("using 2D fallback"));
    }
}
