package com.santap.app.sensor;

/**
 * Detektor guncangan (Shake-to-SANTAP) berbasis filter gravitasi low-pass + percepatan linear.
 * Mengikuti SANTAP SSOT: ambang percepatan linear > 12 m/s^2, butuh 2 puncak dalam jendela singkat
 * untuk mencegah false-positive saat HP hanya diletakkan/dimiringkan, serta debounce 1000 ms.
 */
public class ShakeDetector {

    private static final float GRAVITY_ALPHA = 0.8f;
    private static final float SHAKE_THRESHOLD_MS2 = 12.0f;
    private static final float CANDIDATE_MOTION_THRESHOLD_MS2 = 8.5f;
    private static final long MIN_PEAK_GAP_MS = 70L;
    private static final long SHAKE_WINDOW_MS = 550L;
    private static final int REQUIRED_PEAKS = 2;
    private static final long SHAKE_COOLDOWN_MS = 1000L;

    private final float[] gravity = new float[3];
    private boolean initialized = false;
    private float lastLinearMagnitude = 0f;
    private int peakCount = 0;
    private long firstPeakMs = 0L;
    private long lastPeakMs = 0L;
    private long cooldownUntilMs = 0L;

    public void reset() {
        gravity[0] = 0f;
        gravity[1] = 0f;
        gravity[2] = 0f;
        initialized = false;
        lastLinearMagnitude = 0f;
        peakCount = 0;
        firstPeakMs = 0L;
        lastPeakMs = 0L;
    }

    /**
     * Mereset state puncak/gravitasi sekaligus menahan deteksi kocokan selama cooldownMs
     * (misal saat user baru menutup BottomSheet atau baru kembali ke tab AI).
     */
    public void resetForCooldown(long nowMs, long cooldownMs) {
        reset();
        long until = nowMs + Math.max(0L, cooldownMs);
        if (until > cooldownUntilMs) {
            cooldownUntilMs = until;
        }
    }

    public boolean onAccelerometerChanged(float x, float y, float z, long timestampMs) {
        if (!initialized) {
            gravity[0] = x;
            gravity[1] = y;
            gravity[2] = z;
            initialized = true;
            lastLinearMagnitude = 0f;
            return false;
        }

        gravity[0] = GRAVITY_ALPHA * gravity[0] + (1f - GRAVITY_ALPHA) * x;
        gravity[1] = GRAVITY_ALPHA * gravity[1] + (1f - GRAVITY_ALPHA) * y;
        gravity[2] = GRAVITY_ALPHA * gravity[2] + (1f - GRAVITY_ALPHA) * z;

        float lx = x - gravity[0];
        float ly = y - gravity[1];
        float lz = z - gravity[2];
        lastLinearMagnitude = (float) Math.sqrt(lx * lx + ly * ly + lz * lz);

        if (timestampMs < cooldownUntilMs) {
            return false;
        }

        if (lastLinearMagnitude < SHAKE_THRESHOLD_MS2) {
            if (peakCount > 0 && (timestampMs - firstPeakMs) > SHAKE_WINDOW_MS) {
                peakCount = 0;
                firstPeakMs = 0L;
            }
            return false;
        }

        if (peakCount == 0 || (timestampMs - firstPeakMs) > SHAKE_WINDOW_MS) {
            peakCount = 1;
            firstPeakMs = timestampMs;
            lastPeakMs = timestampMs;
            return false;
        }

        if ((timestampMs - lastPeakMs) >= MIN_PEAK_GAP_MS) {
            peakCount++;
            lastPeakMs = timestampMs;
        }

        if (peakCount >= REQUIRED_PEAKS) {
            peakCount = 0;
            firstPeakMs = 0L;
            lastPeakMs = 0L;
            cooldownUntilMs = timestampMs + SHAKE_COOLDOWN_MS;
            return true;
        }
        return false;
    }

    public boolean isCandidateLinearMotion() {
        return lastLinearMagnitude >= CANDIDATE_MOTION_THRESHOLD_MS2;
    }
}
