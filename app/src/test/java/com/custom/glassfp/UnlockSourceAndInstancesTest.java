package com.custom.glassfp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class UnlockSourceAndInstancesTest {

    @Test public void magiskFingerprintSuccessPlays() {
        UnlockSourceTracker t = new UnlockSourceTracker();
        t.onScannerTouch(1_000L);
        t.onAuthSucceeded(1_400L);
        assertTrue(t.isFingerprintUnlockMagisk(1_700L));
    }

    @Test public void magiskFailThenPinDoesNotPlay() {
        UnlockSourceTracker t = new UnlockSourceTracker();
        t.onScannerTouch(1_000L);
        t.onAuthFailed(1_500L);
        t.onBouncerShown(2_000L);
        t.onCredentialInput(2_600L);
        assertFalse(t.isFingerprintUnlockMagisk(4_000L));
        assertFalse(t.acceptsLateSuccessMagisk(4_000L, 4_300L));
    }

    @Test public void magiskTouchThenBouncerThenUnlockDoesNotPlay() {
        UnlockSourceTracker t = new UnlockSourceTracker();
        t.onScannerTouch(1_000L);
        t.onBouncerShown(1_300L);
        assertFalse(t.isFingerprintUnlockMagisk(3_000L));
    }

    @Test public void magiskStaleSuccessDoesNotPlay() {
        UnlockSourceTracker t = new UnlockSourceTracker();
        t.onAuthSucceeded(1_000L);
        assertFalse(t.isFingerprintUnlockMagisk(4_000L));
    }

    @Test public void magiskLateSuccessAcceptedOnlyWithoutPassword() {
        UnlockSourceTracker t = new UnlockSourceTracker();
        t.onScannerTouch(1_000L);
        assertFalse(t.isFingerprintUnlockMagisk(1_800L));
        assertTrue(t.acceptsLateSuccessMagisk(1_800L, 2_200L));
        UnlockSourceTracker p = new UnlockSourceTracker();
        p.onScannerTouch(1_000L);
        p.onBouncerShown(1_500L);
        assertFalse(p.acceptsLateSuccessMagisk(3_000L, 3_200L));
    }

    @Test public void nonRootFingerprintUnlockPlays() {
        UnlockSourceTracker t = new UnlockSourceTracker();
        t.onScannerTouch(1_000L);
        assertTrue(t.isFingerprintUnlockNonRoot(1_900L));
    }

    @Test public void nonRootFailThenPinDoesNotPlay() {
        UnlockSourceTracker t = new UnlockSourceTracker();
        t.onScannerTouch(1_000L);
        t.onAuthFailed(1_400L);
        assertFalse(t.isFingerprintUnlockNonRoot(1_900L));
        t.onBouncerShown(2_000L);
        t.onCredentialInput(2_500L);
        assertFalse(t.isFingerprintUnlockNonRoot(3_200L));
    }

    @Test public void nonRootTouchThenBouncerThenUnlockDoesNotPlay() {
        UnlockSourceTracker t = new UnlockSourceTracker();
        t.onScannerTouch(1_000L);
        t.onBouncerShown(1_200L);
        assertFalse(t.isFingerprintUnlockNonRoot(1_800L));
    }

    @Test public void nonRootOldTouchOrNoTouchDoesNotPlay() {
        UnlockSourceTracker t = new UnlockSourceTracker();
        assertFalse(t.isFingerprintUnlockNonRoot(5_000L));
        t.onScannerTouch(1_000L);
        assertFalse(t.isFingerprintUnlockNonRoot(2_500L));
    }

    @Test public void nonRootNewTouchAfterBouncerCanPlay() {
        UnlockSourceTracker t = new UnlockSourceTracker();
        t.onBouncerShown(1_000L);
        t.onScannerTouch(2_000L);
        assertTrue(t.isFingerprintUnlockNonRoot(2_600L));
    }

    @Test public void instancesOverlapAndDebounce() {
        AnimationInstances a = new AnimationInstances();
        assertTrue(a.trigger(1_000L));
        assertFalse(a.trigger(1_050L)); // same touch reported twice
        assertTrue(a.trigger(1_200L));  // re-trigger while the first is playing
        assertEquals(2, a.count());
        assertTrue(a.trigger(1_400L));  // 3rd drops the oldest (cap is 2)
        assertEquals(2, a.count());
        assertEquals(1, a.droppedCount());
        assertEquals(1_200L, a.startAt(0));
        a.finish(1_200L);
        assertEquals(1, a.count());
        assertEquals(2, AnimationInstances.MAX_INSTANCES);
    }
}
