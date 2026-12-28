package com.custom.glassfp;

import org.junit.Test;

import static com.custom.glassfp.UdfpsSensorMonitor.Event.*;
import static org.junit.Assert.*;

public class UdfpsSensorMonitorTest {
    private static void check(UdfpsSensorMonitor.Event expected, String line) {
        assertEquals(line, expected, UdfpsSensorMonitor.classifyLine(line));
    }

    @Test public void detectsFingerDown() {
        check(FINGER_DOWN, "D/UdfpsController( 1234): onFingerDown");
        check(FINGER_DOWN, "D/UdfpsController( 1234): onPointerDown x=540 y=1750");
        check(FINGER_DOWN, "V/UdfpsView( 1234): onIlluminated");
        check(FINGER_DOWN, "D/UdfpsControllerOverlay( 1234): configureDisplay");
        check(FINGER_DOWN, "D/UdfpsController( 1234): requestHbm");
        check(FINGER_DOWN, "D/UdfpsController( 1234): lhbm enable");
        check(FINGER_DOWN, "D/UdfpsController( 1234): dispatchOnUiReady");
        check(FINGER_DOWN, "D/FingerprintService(  800): onPointerDown sensorId=0");
        check(FINGER_DOWN, "D/Fingerprint21(  800): onFingerDown");
        check(FINGER_DOWN, "D/FingerprintService(  800): onAcquired acquiredInfo=0");
        check(FINGER_DOWN, "D/BiometricService(  800): onAcquired FINGERPRINT_ACQUIRED_START");
        check(FINGER_DOWN, "D/DeviceEntryUdfpsInteractor: onFingerDown");
    }

    @Test public void detectsAuthenticationResults() {
        check(AUTH_SUCCEEDED, "V/Biometrics/AuthenticationClient(  800): onAuthenticated(true), ID:1");
        check(AUTH_SUCCEEDED, "D/FingerprintService(  800): onAuthenticated(true)");
        check(AUTH_SUCCEEDED, "D/Fingerprint21(  800): authenticated=true");
        check(AUTH_SUCCEEDED, "D/KeyguardUpdateMonitor( 1234): onAuthenticationSucceeded");
        check(AUTH_SUCCEEDED, "D/BiometricService(  800): onBiometricAuthenticated");
        check(AUTH_SUCCEEDED, "D/BiometricScheduler(  800): [Finishing] {[12] com.android.server.biometrics.sensors.fingerprint.aidl.FingerprintAuthenticationClient, proto=3, owner=com.android.systemui, cookie=0, requestId=4, userId=0}, success: true");
        check(AUTH_FAILED, "V/BiometricService(  800): onAuthenticationFailed");
        check(AUTH_FAILED, "D/FingerprintService(  800): authenticated=false");
        check(AUTH_FAILED, "V/Biometrics/AuthenticationClient(  800): onAuthenticated(false), ID:0");
    }

    @Test public void detectsFingerUp() {
        check(FINGER_UP, "D/UdfpsController( 1234): onFingerUp");
        check(FINGER_UP, "D/FingerprintService(  800): onPointerUp");
        check(FINGER_UP, "D/UdfpsControllerOverlay( 1234): unconfigureDisplay");
        check(FINGER_UP, "D/UdfpsController( 1234): lhbm disable");
    }

    @Test public void ignoresNoise() {
        check(NONE, null);
        check(NONE, "");
        check(NONE, "--------- beginning of main");
        check(NONE, "D/UdfpsController( 1234): showUdfpsOverlay | adding window reason=1");
        check(NONE, "V/UdfpsController( 1234): hideUdfpsOverlay | removing window: true");
        check(NONE, "W/UdfpsController( 1234): Null request in onFingerDown");
        check(NONE, "W/UdfpsController( 1234): Mismatched fingerDown: 1 current: 2");
        check(NONE, "W/FingerprintService(  800): No matching provider for onFingerDown, sensorId: 0");
        check(NONE, "E/FingerprintService(  800): Remote exception in onAuthenticationSucceeded()");
        check(NONE, "D/FingerprintService(  800): onAcquired ACQUIRED_VENDOR vendorCode=3");
        check(NONE, "D/Fingerprint21(  800): onAcquired FINGERPRINT_ACQUIRED_VENDOR idle");
        check(NONE, "D/BiometricScheduler(  800): [Started] {[12] com.android.server.biometrics.sensors.fingerprint.aidl.FingerprintAuthenticationClient}, success: true");
        check(NONE, "D/BiometricScheduler(  800): [Finishing] {[13] com.android.server.biometrics.sensors.face.aidl.FaceAuthenticationClient}, success: true");
        check(NONE, "D/BiometricScheduler(  800): [Finishing] {[12] com.android.server.biometrics.sensors.fingerprint.aidl.FingerprintAuthenticationClient}, success: false");
        check(NONE, "D/KeyguardUpdateMonitor( 1234): onBiometricAuthenticated face unlock");
        check(NONE, "D/ActivityManager(  800): onFingerDown");
        check(NONE, "I/GlassFP-Udfps( 2000): FINGER_DOWN: D/UdfpsController( 1234): onFingerDown");
        check(NONE, "D/KeyguardUpdateMonitor( 1234): handleKeyguardDone");
    }

    @Test public void debouncesSinglePressBurst() {
        UdfpsSensorMonitor.Debouncer d = new UdfpsSensorMonitor.Debouncer();
        assertTrue(d.accept(FINGER_DOWN, 1000));
        assertFalse(d.accept(FINGER_DOWN, 1010));
        assertFalse(d.accept(FINGER_DOWN, 1349));
        assertTrue(d.accept(AUTH_SUCCEEDED, 1400));
        assertFalse(d.accept(AUTH_SUCCEEDED, 1420));
        assertTrue(d.accept(FINGER_UP, 1500));
        assertTrue(d.accept(FINGER_DOWN, 2000));
        assertTrue(d.accept(AUTH_FAILED, 2200));
        assertFalse(d.accept(NONE, 3000));
    }

    @Test public void scannerRadiusDependsOnlyOnDensity() throws Exception {
        assertEquals(78.75f, PrefsHelper.computeScannerHitRadiusPx(420f / 160f), 0.01f);
        assertEquals(90f, PrefsHelper.computeScannerHitRadiusPx(3f), 0.01f);
        assertEquals(64f, PrefsHelper.computeScannerHitRadiusPx(1f), 0.01f);
        assertEquals(125f, PrefsHelper.computeScannerHitRadiusPx(5f), 0.01f);
        assertEquals(1, PrefsHelper.class.getMethod("computeScannerHitRadiusPx", float.class).getParameterCount());

        java.io.File src = new java.io.File("src/main/java/com/custom/glassfp/TouchDetectorOverlayService.java");
        if (!src.exists()) src = new java.io.File("app/src/main/java/com/custom/glassfp/TouchDetectorOverlayService.java");
        String service = new String(java.nio.file.Files.readAllBytes(src.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        int start = service.indexOf("private void onRootTouchDown");
        int end = service.indexOf("private void onLockscreenTouch", start);
        assertTrue(start >= 0 && end > start);
        String hitTest = service.substring(start, end);
        assertTrue(hitTest.contains("computeScannerHitRadiusPx"));
        assertFalse(hitTest.contains("effectSize"));
        assertFalse(hitTest.contains("effect_size"));
        assertFalse(hitTest.contains("\"size\""));
    }

    @Test public void monitorCommandIsValidShell() throws Exception {
        String cmd = UdfpsSensorMonitor.monitorCommand();
        assertTrue(cmd.contains("UdfpsController:V"));
        assertTrue(cmd.contains("'*:S'"));
        Process p = new ProcessBuilder("sh", "-n", "-c", cmd).start();
        assertEquals(0, p.waitFor());
    }
}
