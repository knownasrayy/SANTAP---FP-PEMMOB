package com.santap.app.sensor;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ShakeDetectorTest {

    @Test
    public void steadyGravityAndSlowTilt_neverTriggerShake() {
        ShakeDetector detector = new ShakeDetector();
        for (long t = 0L; t <= 1000L; t += 50L) {
            assertFalse(detector.onAccelerometerChanged(0f, 0f, 9.81f, t));
        }
        for (int i = 0; i < 20; i++) {
            double rad = i * Math.PI / 40.0;
            float x = (float) (9.81 * Math.sin(rad));
            float z = (float) (9.81 * Math.cos(rad));
            assertFalse(detector.onAccelerometerChanged(x, 0f, z, 1100L + i * 60L));
        }
    }

    @Test
    public void singleBump_doesNotFalseTrigger() {
        ShakeDetector detector = new ShakeDetector();
        detector.onAccelerometerChanged(0f, 0f, 9.81f, 1000L);
        assertFalse(detector.onAccelerometerChanged(26f, 0f, 9.81f, 1080L));
    }

    @Test
    public void twoPeaksWithinWindow_triggersAndEnforcesCooldown() {
        ShakeDetector detector = new ShakeDetector();
        detector.onAccelerometerChanged(0f, 0f, 9.81f, 2000L);
        assertFalse(detector.onAccelerometerChanged(24f, 0f, 9.81f, 2080L));
        assertTrue(detector.isCandidateLinearMotion());
        assertTrue(detector.onAccelerometerChanged(-24f, 0f, 9.81f, 2200L));

        // Immediate repeat inside 1000 ms cooldown must be suppressed
        assertFalse(detector.onAccelerometerChanged(26f, 0f, 9.81f, 2400L));
        assertFalse(detector.onAccelerometerChanged(-26f, 0f, 9.81f, 2520L));
    }

    @Test
    public void resetForCooldown_blocksUntilExpiryThenTriggersCleanly() {
        ShakeDetector detector = new ShakeDetector();
        detector.resetForCooldown(5000L, 900L);
        detector.onAccelerometerChanged(0f, 0f, 9.81f, 5100L);
        assertFalse(detector.onAccelerometerChanged(28f, 0f, 9.81f, 5200L));
        assertFalse(detector.onAccelerometerChanged(-28f, 0f, 9.81f, 5350L));

        // After 5900 ms cooldown expires, valid 2-peak shake triggers
        detector.onAccelerometerChanged(0f, 0f, 9.81f, 5950L);
        assertFalse(detector.onAccelerometerChanged(28f, 0f, 9.81f, 6030L));
        assertTrue(detector.onAccelerometerChanged(-28f, 0f, 9.81f, 6160L));
    }
}
