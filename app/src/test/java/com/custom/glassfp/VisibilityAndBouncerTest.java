package com.custom.glassfp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class VisibilityAndBouncerTest {
    @Test
    public void failedAttemptRestoresIconQuickly() {
        IconVisibilityController c = new IconVisibilityController(IconVisibilityController.MAGISK_FALLBACK_MS);
        assertTrue(c.isVisible(0));
        c.onFingerDown(1000);
        assertFalse(c.isVisible(1050));
        c.onFingerUp(1300);
        assertFalse(c.isVisible(1400));
        assertTrue(c.isVisible(1300 + IconVisibilityController.RESTORE_DELAY_MS));
        assertTrue(IconVisibilityController.RESTORE_DELAY_MS <= 200L);

        IconVisibilityController f = new IconVisibilityController(IconVisibilityController.NONROOT_FALLBACK_MS);
        f.onFingerDown(0);
        f.onAuthFailed(300);
        assertFalse(f.isVisible(400));
        assertTrue(f.isVisible(300 + IconVisibilityController.RESTORE_DELAY_MS));
    }

    @Test
    public void missingReleaseFallsBackWithinLimits() {
        IconVisibilityController n = new IconVisibilityController(IconVisibilityController.NONROOT_FALLBACK_MS);
        n.onFingerDown(0);
        assertFalse(n.isVisible(450));
        assertTrue(n.isVisible(500));
        IconVisibilityController m = new IconVisibilityController(IconVisibilityController.MAGISK_FALLBACK_MS);
        m.onFingerDown(0);
        assertFalse(m.isVisible(550));
        assertTrue(m.isVisible(600));
        assertTrue(IconVisibilityController.NONROOT_FALLBACK_MS <= 500L);
    }

    @Test
    public void successKeepsIconHiddenUntilLockedAgain() {
        IconVisibilityController c = new IconVisibilityController(IconVisibilityController.MAGISK_FALLBACK_MS);
        c.onFingerDown(0);
        c.onAuthSucceeded(200);
        c.onFingerUp(250);
        assertFalse(c.isVisible(500));
        c.onKeyguardLocked(false, 600);
        assertFalse(c.isVisible(5000));
        c.onKeyguardLocked(true, 9000);
        assertTrue(c.isVisible(9000));
    }

    @Test
    public void bouncerKeepsIconHidden() {
        IconVisibilityController c = new IconVisibilityController(IconVisibilityController.NONROOT_FALLBACK_MS);
        c.onBouncerShown(true, 0);
        assertFalse(c.isVisible(10));
        c.onFingerDown(100);
        c.onFingerUp(300);
        c.onAuthFailed(320);
        assertFalse(c.isVisible(600));
        assertFalse(c.isVisible(5000));
        c.onBouncerShown(false, 5100);
        assertTrue(c.isVisible(5100 + IconVisibilityController.RESTORE_DELAY_MS));
    }

    @Test
    public void bouncerMatcherRecognizesCredentialViews() {
        assertTrue(BouncerDetector.matchesBouncer("com.android.systemui:id/keyguard_pin_view", null, null, null));
        assertTrue(BouncerDetector.matchesBouncer("com.android.systemui:id/keyguard_password_view", null, null, null));
        assertTrue(BouncerDetector.matchesBouncer("com.android.systemui:id/keyguard_pattern_view", null, null, null));
        assertTrue(BouncerDetector.matchesBouncer("com.android.systemui:id/keyguard_sim_pin_view", null, null, null));
        assertTrue(BouncerDetector.matchesBouncer("com.android.systemui:id/pinEntry", null, null, null));
        assertTrue(BouncerDetector.matchesBouncer(null, "com.android.keyguard.KeyguardPINView", null, null));
        assertTrue(BouncerDetector.matchesBouncer(null, null, null, "PIN area"));
        assertTrue(BouncerDetector.matchesBouncer(null, null, "Enter PIN", null));
        assertTrue(BouncerDetector.matchesBouncer(null, null, "Введите PIN-код", null));
        assertFalse(BouncerDetector.matchesBouncer("com.android.systemui:id/keyguard_clock_container",
            "android.widget.FrameLayout", "12:30", "Fingerprint sensor"));
        assertFalse(BouncerDetector.matchesBouncer(null, null, null, null));
        assertTrue(BouncerDetector.isSystemUiPackage("com.android.systemui"));
        assertFalse(BouncerDetector.isSystemUiPackage("com.android.launcher3"));
    }

    @Test
    public void fortyOpaqueIconsWithStableIds() {
        assertEquals(40, IconPresetCatalog.all().size());
        java.util.Set<String> names = new java.util.HashSet<>();
        for (int id = 0; id < 40; id++) {
            assertEquals(id, IconPresetCatalog.findById(id).id);
            assertTrue(names.add(IconPresetCatalog.findById(id).en));
        }
        assertEquals("Polaris Star", IconPresetCatalog.findById(19).en);
        assertEquals("Realme GT", IconPresetCatalog.findById(20).en);
        assertEquals("Galaxy Spiral", IconPresetCatalog.findById(39).en);
        assertEquals(0, IconPresetCatalog.normalizeId(40));
        assertEquals(100, AnimationCatalog.all().size());
    }
}
