package com.santap.app.ui.sensor;

import android.hardware.SensorManager;

import androidx.appcompat.app.AppCompatDelegate;

import com.santap.app.data.SantapRepository;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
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
}
