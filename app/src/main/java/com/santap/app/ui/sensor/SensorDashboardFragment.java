package com.santap.app.ui.sensor;

import android.app.Activity;
import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.santap.app.R;
import com.santap.app.data.SantapRepository;

import java.util.Locale;

public class SensorDashboardFragment extends Fragment implements SensorEventListener {

    private static final long UI_THROTTLE_MS = 120L;
    private static final long LUX_THEME_DWELL_MS = 1500L;

    private SantapRepository repository;

    private TextView tvWeatherTitle;
    private TextView tvWeatherDetail;
    private TextView tvGpsValue;
    private TextView tvAccelValue;
    private TextView tvAccelStatus;
    private TextView tvLightValue;
    private TextView tvLightStatus;
    private TextView tvMagnetValue;
    private TextView tvMagnetStatus;

    private SensorManager sensorManager;
    private Sensor accelSensor;
    private Sensor lightSensor;
    private Sensor magnetSensor;

    private final float[] accelData = new float[3];
    private final float[] magnetData = new float[3];
    private final float[] rotationMatrix = new float[9];
    private final float[] orientation = new float[3];
    private boolean hasAccel = false;
    private boolean hasMagnet = false;
    private long lastAccelUiMs = 0L;
    private long lastLightUiMs = 0L;
    private long lastMagnetUiMs = 0L;
    private int pendingNightMode = AppCompatDelegate.MODE_NIGHT_UNSPECIFIED;
    private long pendingNightModeSinceMs = 0L;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_sensor_dashboard, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        repository = SantapRepository.getInstance();

        tvWeatherTitle = view.findViewById(R.id.tvSensorWeatherTitle);
        tvWeatherDetail = view.findViewById(R.id.tvSensorWeatherDetail);
        tvGpsValue = view.findViewById(R.id.tvGpsValue);
        tvAccelValue = view.findViewById(R.id.tvAccelValue);
        tvAccelStatus = view.findViewById(R.id.tvAccelStatus);
        tvLightValue = view.findViewById(R.id.tvLightValue);
        tvLightStatus = view.findViewById(R.id.tvLightStatus);
        tvMagnetValue = view.findViewById(R.id.tvMagnetValue);
        tvMagnetStatus = view.findViewById(R.id.tvMagnetStatus);

        refreshHeaderAndGps();

        sensorManager = (SensorManager) requireContext().getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) {
            accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            lightSensor = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT);
            magnetSensor = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        }

        checkSensorAvailability(accelSensor, tvAccelStatus, tvAccelValue);
        checkSensorAvailability(lightSensor, tvLightStatus, tvLightValue);
        checkSensorAvailability(magnetSensor, tvMagnetStatus, tvMagnetValue);
    }

    private void refreshHeaderAndGps() {
        if (repository == null) return;
        if (tvWeatherTitle != null) {
            tvWeatherTitle.setText(repository.getCurrentWeatherSummary() + " • " + repository.getCurrentDayNight());
        }
        if (tvWeatherDetail != null) {
            tvWeatherDetail.setText("Kelembapan: " + repository.getCurrentHumidity()
                    + "% • Sumber: " + repository.getCurrentWeatherSource());
        }
        if (tvGpsValue != null) {
            tvGpsValue.setText(String.format(Locale.US, "%.4f, %.4f",
                    repository.getCurrentLat(), repository.getCurrentLon()));
        }
    }

    private void checkSensorAvailability(Sensor sensor, TextView statusView, TextView valueView) {
        if (sensor == null) {
            statusView.setText("● Tidak Tersedia");
            statusView.setTextColor(ContextCompat.getColor(requireContext(), R.color.santap_danger));
            valueView.setText("Perangkat tidak memiliki sensor ini");
        } else {
            statusView.setText("● Aktif / Siap");
            statusView.setTextColor(ContextCompat.getColor(requireContext(), R.color.score_high));
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshHeaderAndGps();
        if (repository != null) {
            repository.fetchLiveWeatherAsync(false, () -> {
                Activity act = getActivity();
                if (act == null) return;
                act.runOnUiThread(() -> {
                    if (isAdded() && getView() != null) {
                        refreshHeaderAndGps();
                    }
                });
            });
        }
        if (sensorManager == null) return;
        if (accelSensor != null) sensorManager.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_UI);
        if (lightSensor != null) sensorManager.registerListener(this, lightSensor, SensorManager.SENSOR_DELAY_UI);
        if (magnetSensor != null) sensorManager.registerListener(this, magnetSensor, SensorManager.SENSOR_DELAY_UI);
    }

    @Override
    public void onPause() {
        super.onPause();
        pendingNightMode = AppCompatDelegate.MODE_NIGHT_UNSPECIFIED;
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        long now = SystemClock.uptimeMillis();
        int type = event.sensor.getType();
        if (type == Sensor.TYPE_ACCELEROMETER) {
            System.arraycopy(event.values, 0, accelData, 0, 3);
            hasAccel = true;
            if (now - lastAccelUiMs >= UI_THROTTLE_MS) {
                lastAccelUiMs = now;
                double mag = Math.sqrt(accelData[0] * accelData[0] + accelData[1] * accelData[1] + accelData[2] * accelData[2]);
                double deltaG = Math.abs(mag - 9.81);
                String state = deltaG > 12.0 ? "Shake!" : "Diam";
                tvAccelValue.setText(String.format(Locale.getDefault(), "Δg: %.2f m/s² (%s)", deltaG, state));
            }
        } else if (type == Sensor.TYPE_LIGHT) {
            float lux = event.values[0];
            if (repository != null) {
                repository.updateAmbientLux(lux);
            }
            String modeLabel;
            int targetNightMode = AppCompatDelegate.MODE_NIGHT_UNSPECIFIED;
            if (lux < 10f) {
                modeLabel = "Gelap (Dark Mode)";
                targetNightMode = AppCompatDelegate.MODE_NIGHT_YES;
            } else if (lux > 80f) {
                modeLabel = "Terang (Light Mode)";
                targetNightMode = AppCompatDelegate.MODE_NIGHT_NO;
            } else {
                modeLabel = "Redup (Deadband)";
                pendingNightMode = AppCompatDelegate.MODE_NIGHT_UNSPECIFIED;
            }

            if (now - lastLightUiMs >= UI_THROTTLE_MS) {
                lastLightUiMs = now;
                tvLightValue.setText(String.format(Locale.getDefault(), "%.1f Lux • %s", lux, modeLabel));
            }

            if (targetNightMode != AppCompatDelegate.MODE_NIGHT_UNSPECIFIED
                    && AppCompatDelegate.getDefaultNightMode() != targetNightMode) {
                if (pendingNightMode != targetNightMode) {
                    pendingNightMode = targetNightMode;
                    pendingNightModeSinceMs = now;
                } else if (now - pendingNightModeSinceMs >= LUX_THEME_DWELL_MS) {
                    pendingNightMode = AppCompatDelegate.MODE_NIGHT_UNSPECIFIED;
                    AppCompatDelegate.setDefaultNightMode(targetNightMode);
                }
            }
        } else if (type == Sensor.TYPE_MAGNETIC_FIELD) {
            System.arraycopy(event.values, 0, magnetData, 0, 3);
            hasMagnet = true;
        }

        if (hasAccel && hasMagnet && (type == Sensor.TYPE_ACCELEROMETER || type == Sensor.TYPE_MAGNETIC_FIELD)
                && (now - lastMagnetUiMs >= UI_THROTTLE_MS)) {
            if (SensorManager.getRotationMatrix(rotationMatrix, null, accelData, magnetData)) {
                lastMagnetUiMs = now;
                SensorManager.getOrientation(rotationMatrix, orientation);
                float azimuth = ((float) Math.toDegrees(orientation[0]) + 360f) % 360f;
                tvMagnetValue.setText(String.format(Locale.getDefault(), "Azimuth: %.0f° (%s)", azimuth, getDirectionLabel(azimuth)));
            }
        }
    }

    private String getDirectionLabel(float deg) {
        if (deg >= 315 || deg < 45) return "Utara";
        if (deg >= 45 && deg < 135) return "Timur";
        if (deg >= 135 && deg < 225) return "Selatan";
        return "Barat";
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        // No-op
    }
}
