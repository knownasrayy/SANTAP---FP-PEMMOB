package com.santap.app.ui.sensor;

import android.hardware.SensorManager;

import androidx.appcompat.app.AppCompatDelegate;

import com.santap.app.data.SantapRepository;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SensorStatusFormatterTest {

    @Test
    public void formatSensorAccuracyLabel_mapsAllSensorStatusLevels() {
        assertEquals("● Aktif • Akurasi: Tinggi",
                SensorDashboardFragment.formatSensorAccuracyLabel(SensorManager.SENSOR_STATUS_ACCURACY_HIGH));
        assertEquals("● Aktif • Akurasi: Sedang",
                SensorDashboardFragment.formatSensorAccuracyLabel(SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM));
        assertEquals("● Aktif • Akurasi: Rendah",
                SensorDashboardFragment.formatSensorAccuracyLabel(SensorManager.SENSOR_STATUS_ACCURACY_LOW));
        assertEquals("● Akurasi: Tidak Stabil",
                SensorDashboardFragment.formatSensorAccuracyLabel(SensorManager.SENSOR_STATUS_UNRELIABLE));
        assertEquals("● Akurasi: Tidak Stabil",
                SensorDashboardFragment.formatSensorAccuracyLabel(SensorManager.SENSOR_STATUS_NO_CONTACT));
    }

    @Test
    public void formatGpsStatusLabel_handlesPermissionProviderAndAccuracy() {
        assertEquals("● Izin Lokasi Belum Aktif",
                SantapRepository.formatGpsStatusLabel(false, true, 10f, "GPS"));
        assertEquals("● GPS Nonaktif (Default)",
                SantapRepository.formatGpsStatusLabel(true, false, 10f, "GPS"));
        String activeWithAcc = SantapRepository.formatGpsStatusLabel(true, true, 12.4f, "GPS Real-Time");
        assertTrue(activeWithAcc.contains("● Aktif"));
        assertTrue(activeWithAcc.contains("12 m"));
        assertEquals("● Aktif (Mode Kampus ITS)",
                SantapRepository.formatGpsStatusLabel(true, true, -1f, "Mode Kampus ITS"));
    }

    @Test
    public void resolveHysteresisNightMode_respectsThresholdsAndDeadband() {
        assertEquals(AppCompatDelegate.MODE_NIGHT_YES,
                SantapRepository.resolveHysteresisNightMode(5.0f, AppCompatDelegate.MODE_NIGHT_NO, true));
        assertEquals(AppCompatDelegate.MODE_NIGHT_NO,
                SantapRepository.resolveHysteresisNightMode(120.0f, AppCompatDelegate.MODE_NIGHT_YES, false));
        // Deadband preserves existing active mode
        assertEquals(AppCompatDelegate.MODE_NIGHT_YES,
                SantapRepository.resolveHysteresisNightMode(35.0f, AppCompatDelegate.MODE_NIGHT_YES, true));
        assertEquals(AppCompatDelegate.MODE_NIGHT_NO,
                SantapRepository.resolveHysteresisNightMode(35.0f, AppCompatDelegate.MODE_NIGHT_NO, false));
        // Initial unspecified mode at night defaults to Dark Mode
        assertEquals(AppCompatDelegate.MODE_NIGHT_YES,
                SantapRepository.resolveHysteresisNightMode(35.0f, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM, false));
    }

    @Test
    public void pendingShakeTestInAi_isConsumedOnce() {
        SantapRepository repo = SantapRepository.getInstance();
        repo.requestPendingShakeTestInAi();
        assertTrue(repo.consumePendingShakeTestInAi());
        assertFalse(repo.consumePendingShakeTestInAi());
    }

    @Test
    public void manualOverrideAndAccurateGpsFilter_rejectCoarseJumpsAndJitter() {
        long now = System.currentTimeMillis();
        // Tolak koordinat default emulator US
        assertFalse(SantapRepository.isAcceptableLocationCandidate(
                37.422, -122.084, 5f, now, -7.2820, 112.7944, 10f, now - 1000L, true));

        // Tolak lompatan kasar cell-tower (akurasi 600m) saat fix GPS aktif akurat (10m)
        assertFalse(SantapRepository.isAcceptableLocationCandidate(
                -7.2650, 112.7400, 600f, now, -7.2820, 112.7944, 10f, now - 5000L, true));

        // Tolak micro-jitter (< 12m) saat diam dengan akurasi tidak membaik signifikan
        assertFalse(SantapRepository.isAcceptableLocationCandidate(
                -7.28203, 112.79442, 12f, now, -7.28200, 112.79440, 10f, now - 5000L, true));

        // Terima jika akurasi meningkat signifikan (60m -> 8m)
        assertTrue(SantapRepository.isAcceptableLocationCandidate(
                -7.2823, 112.7947, 8f, now, -7.2820, 112.7944, 60f, now - 5000L, true));

        SantapRepository repo = SantapRepository.getInstance();
        repo.updateLocation(-7.2654, 112.7425, -1f, "Lokasi Saya (Manual)");
        assertTrue(repo.isManualLocationOverride());
        assertFalse(repo.updateGpsFixIfBetter(-7.2800, 112.7900, 6f, now + 5000L, "Fused GPS"));
        assertEquals(-7.2654, repo.getCurrentLat(), 0.0001);

        repo.setManualLocationOverride(false);
        assertTrue(repo.updateGpsFixIfBetter(SantapRepository.DEFAULT_LAT, SantapRepository.DEFAULT_LON, 8f, now + 10000L, "Fused GPS"));
        assertFalse(repo.isManualLocationOverride());
        assertEquals(8f, repo.getCurrentLocationAccuracyMeters(), 0.01f);
    }
}
