package com.custom.glassfp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class TriggerGateTest {

    @Test public void onePressWithMixedSourcesStartsOnce() {
        TriggerGate g = new TriggerGate();
        int starts = 0;
        if (g.onSignal("outside-touch", 1_000L)) starts++;
        if (g.onFingerDown("raw-touch", 1_010L)) starts++;
        if (g.onFingerDown("udfps-down", 1_060L)) starts++;
        if (g.onSignal("a11y-fingerprint", 1_250L)) starts++;
        if (g.onSignal("udfps-auth-succeeded", 1_420L)) starts++;
        if (g.onSignal("screen-on-replay", 1_600L)) starts++;
        if (g.onSignal("outside-touch", 1_900L)) starts++;
        assertEquals(1, starts);
    }

    @Test public void downUpDownStartsTwice() {
        TriggerGate g = new TriggerGate();
        assertTrue(g.onFingerDown("udfps-down", 1_000L));
        assertFalse(g.onSignal("udfps-auth-succeeded", 1_300L));
        g.onFingerUp("udfps-up", 1_450L);
        assertTrue(g.onFingerDown("udfps-down", 1_700L));
        assertFalse(g.onSignal("udfps-auth-succeeded", 1_950L));
        assertEquals(2, g.startCount());
    }

    @Test public void quickRetapAfterReleaseStartsAgain() {
        TriggerGate g = new TriggerGate();
        assertTrue(g.onFingerDown("raw-touch", 1_000L));
        g.onFingerUp("raw-touch-up", 1_150L);
        assertTrue(g.onFingerDown("raw-touch", 1_300L)); // deliberate re-tap within 500 ms
    }

    @Test public void outsideTouchSpamWithin500msStartsOnce() {
        TriggerGate g = new TriggerGate();
        int starts = 0;
        for (long t = 1_000L; t <= 3_000L; t += 150L) {
            if (g.onSignal("outside-touch", t)) starts++;
        }
        assertEquals(1, starts);
        // After a quiet gap a new press is accepted.
        if (g.onSignal("outside-touch", 2_950L + TriggerGate.QUIET_GAP_MS)) starts++;
        assertEquals(2, starts);
    }

    @Test public void screenOnReplayOfSamePressDoesNotStartAgain() {
        TriggerGate g = new TriggerGate();
        assertTrue(g.onSignal("outside-touch", 5_000L));
        assertFalse(g.onSignal("screen-on-replay", 5_300L));
    }

    @Test public void unlockTransitionDuringRunningInstanceStartsNothing() {
        TriggerGate g = new TriggerGate();
        assertTrue(g.onFingerDown("udfps-down", 1_000L));
        assertFalse(g.onUnlockTransition("unlock", 1_500L, true));
        assertTrue(g.onUnlockTransition("unlock", 4_000L, false));
    }

    @Test public void longHoldThenLateSuccessDoesNotRestart() {
        TriggerGate g = new TriggerGate();
        assertTrue(g.onFingerDown("udfps-down", 1_000L));
        assertFalse(g.onSignal("udfps-auth-succeeded", 1_900L)); // > quiet gap, but finger still down
    }

    @Test public void resetOpensNewSession() {
        TriggerGate g = new TriggerGate();
        assertTrue(g.onSignal("outside-touch", 1_000L));
        g.reset();
        assertTrue(g.onSignal("outside-touch", 1_100L));
    }

    @Test public void unlockTransitionDedupesDuplicateUnlockWithin350ms() {
        TriggerGate g = new TriggerGate();
        assertEquals(350L, TriggerGate.UNLOCK_DEDUPE_MS);
        assertTrue(g.onUnlockTransition("display", 1000L, false));
        assertFalse(g.onUnlockTransition("user-present", 1100L, false));
        assertFalse(g.onUnlockTransition("a11y", 1349L, false));
        assertTrue(g.onUnlockTransition("later-unlock", 1350L, false));
    }
}
