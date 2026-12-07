package com.santap.app.ui.sensor;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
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
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.santap.app.R;
import com.santap.app.data.SantapRepository;
import com.santap.app.ui.common.AtmosphericShaderView;
import com.santap.app.ui.common.SantapMotion;
import com.santap.app.ui.main.MainActivity;

import java.util.Locale;

public class SensorDashboardFragment extends Fragment
        implements SensorEventListener, SantapRepository.WeatherContextListener {

    private static final long UI_THROTTLE_MS = 120L;
    private static final double SHAKE_THRESHOLD_DELTA_G = 12.0;
    private static final long SHAKE_REDIRECT_DEBOUNCE_MS = 1000L;

    private SantapRepository repository;

    private TextView tvWeatherTitle;
    private TextView tvWeatherDetail;
    private AtmosphericShaderView shaderHeaderSensor;
    private TextView tvGpsValue;
    private TextView tvGpsStatus;
    private TextView tvAccelValue;
    private TextView tvAccelStatus;
    private TextView tvLightValue;
    private TextView tvLightStatus;
    private TextView tvMagnetValue;
    private TextView tvMagnetStatus;
    private TextView tvLuxModePill;
    private TextView tvLuxGaugeReading;
    private View luxGaugeTrackContainer;
    private View viewLuxThumb;
    private float latestGaugeLux = 30.0f;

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
    private boolean hasLiveLightReading = false;
    private long lastAccelUiMs = 0L;
    private long lastLightUiMs = 0L;
    private long lastMagnetUiMs = 0L;
    private long lastShakeRedirectMs = 0L;

    private int lastAccelAccuracy = Integer.MIN_VALUE;
    private int lastLightAccuracy = Integer.MIN_VALUE;
    private int lastMagnetAccuracy = Integer.MIN_VALUE;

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
        shaderHeaderSensor = view.findViewById(R.id.shaderHeaderSensor);
        tvGpsValue = view.findViewById(R.id.tvGpsValue);
        tvGpsStatus = view.findViewById(R.id.tvGpsStatus);
        tvAccelValue = view.findViewById(R.id.tvAccelValue);
        tvAccelStatus = view.findViewById(R.id.tvAccelStatus);
        tvLightValue = view.findViewById(R.id.tvLightValue);
        tvLightStatus = view.findViewById(R.id.tvLightStatus);
        tvMagnetValue = view.findViewById(R.id.tvMagnetValue);
        tvMagnetStatus = view.findViewById(R.id.tvMagnetStatus);
        tvLuxModePill = view.findViewById(R.id.tvLuxModePill);
        tvLuxGaugeReading = view.findViewById(R.id.tvLuxGaugeReading);
        luxGaugeTrackContainer = view.findViewById(R.id.luxGaugeTrackContainer);
        viewLuxThumb = view.findViewById(R.id.viewLuxThumb);

        bindWeatherAndLocationUi();

        sensorManager = (SensorManager) requireContext().getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) {
            accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            lightSensor = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT);
            magnetSensor = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        }

        checkSensorAvailability(accelSensor, tvAccelStatus, tvAccelValue);
        checkSensorAvailability(lightSensor, tvLightStatus, tvLightValue);
        checkSensorAvailability(magnetSensor, tvMagnetStatus, tvMagnetValue);

        View cardAccelSensor = view.findViewById(R.id.cardAccelSensor);
        if (cardAccelSensor != null) {
            cardAccelSensor.setOnClickListener(v -> {
                SantapMotion.animateSelectionPop(cardAccelSensor);
                openAiTabForShakeTest();
            });
        }
        View cardMagnetSensor = view.findViewById(R.id.cardMagnetSensor);
        if (cardMagnetSensor != null) {
            cardMagnetSensor.setOnClickListener(v -> {
                SantapMotion.animateSelectionPop(cardMagnetSensor);
                if (getActivity() instanceof MainActivity) {
                    ((MainActivity) getActivity()).switchToTab(R.id.nav_map);
                }
            });
        }
        if (luxGaugeTrackContainer != null) {
            luxGaugeTrackContainer.post(() -> updateLuxGauge(latestGaugeLux));
        }
    }

    private void openAiTabForShakeTest() {
        if (!isAdded()) {
            return;
        }
        if (repository != null) {
            repository.requestPendingShakeTestInAi();
        }
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).switchToTab(R.id.nav_ai);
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

    private void bindWeatherAndLocationUi() {
        if (!isAdded() || repository == null) {
            return;
        }
        if (tvWeatherTitle != null) {
            tvWeatherTitle.setText(repository.getCurrentWeatherSummary() + " • " + repository.getCurrentDayNight());
        }
        if (shaderHeaderSensor != null) {
            shaderHeaderSensor.setAtmosphere(repository.isCurrentRaining(), repository.isCurrentDay());
        }
        if (tvWeatherDetail != null) {
            tvWeatherDetail.setText(repository.getCurrentWeatherDetailText());
        }
        if (tvGpsValue != null) {
            tvGpsValue.setText(String.format(Locale.US, "%.4f, %.4f",
                    repository.getCurrentLat(), repository.getCurrentLon()));
        }
        if (tvLightValue != null && lightSensor != null && !hasLiveLightReading) {
            boolean isNight = "Malam".equalsIgnoreCase(repository.getCurrentDayNight());
            float cachedLux = repository.getCurrentAmbientLux();
            tvLightValue.setText(String.format(Locale.getDefault(), "%.1f Lux • %s",
                    cachedLux,
                    isNight ? "Sedang Malam" : "Sedang Siang"));
            updateLuxGauge(cachedLux);
        } else {
            updateLuxGauge(repository.getCurrentAmbientLux());
        }
        if (tvGpsStatus != null) {
            boolean hasPerm = hasLocationPermission();
            boolean providerOn = repository.isCurrentGpsProviderEnabled();
            tvGpsStatus.setText(SantapRepository.formatGpsStatusLabel(
                    hasPerm,
                    providerOn,
                    repository.getCurrentLocationAccuracyMeters(),
                    repository.getCurrentLocationSource()));
            int colorRes = !hasPerm ? R.color.santap_danger
                    : (providerOn ? R.color.score_high : R.color.score_medium);
            tvGpsStatus.setTextColor(ContextCompat.getColor(requireContext(), colorRes));
        }
    }

    private boolean hasLocationPermission() {
        Context ctx = getContext();
        if (ctx == null) {
            return false;
        }
        return ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onWeatherContextUpdated() {
        bindWeatherAndLocationUi();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (repository != null) {
            repository.addWeatherListener(this);
            repository.refreshWeatherAsync(requireContext(), false);
            bindWeatherAndLocationUi();
        }
        if (sensorManager == null) return;
        if (accelSensor != null) sensorManager.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_UI);
        if (lightSensor != null) sensorManager.registerListener(this, lightSensor, SensorManager.SENSOR_DELAY_UI);
        if (magnetSensor != null) sensorManager.registerListener(this, magnetSensor, SensorManager.SENSOR_DELAY_UI);
    }

    @Override
    public void onPause() {
        super.onPause();
        if (repository != null) {
            repository.removeWeatherListener(this);
        }
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        long now = SystemClock.uptimeMillis();
        int type = event.sensor.getType();
        if (type == Sensor.TYPE_ACCELEROMETER) {
            if (lastAccelAccuracy != event.accuracy) {
                applySensorAccuracy(type, event.accuracy);
            }
            System.arraycopy(event.values, 0, accelData, 0, 3);
            hasAccel = true;
            double mag = Math.sqrt(accelData[0] * accelData[0] + accelData[1] * accelData[1] + accelData[2] * accelData[2]);
            double deltaG = Math.abs(mag - 9.81);
            if (deltaG > SHAKE_THRESHOLD_DELTA_G && (now - lastShakeRedirectMs) >= SHAKE_REDIRECT_DEBOUNCE_MS) {
                lastShakeRedirectMs = now;
                openAiTabForShakeTest();
                return;
            }
            if (now - lastAccelUiMs >= UI_THROTTLE_MS) {
                lastAccelUiMs = now;
                String state = deltaG > SHAKE_THRESHOLD_DELTA_G ? "Shake!" : "Diam";
                tvAccelValue.setText(String.format(Locale.getDefault(), "Δg: %.2f m/s² (%s)", deltaG, state));
            }
        } else if (type == Sensor.TYPE_LIGHT) {
            if (lastLightAccuracy != event.accuracy) {
                applySensorAccuracy(type, event.accuracy);
            }
            float lux = event.values[0];
            hasLiveLightReading = true;
            // Auto Dark Mode hysteresis ditangani terpusat di MainActivity; cukup sinkron nilai Lux (BUG-SANTAP-015/017)
            if (repository != null) {
                repository.updateAmbientLux(lux);
            }
            if (now - lastLightUiMs >= UI_THROTTLE_MS) {
                lastLightUiMs = now;
                String periodLabel = lux < 50f ? "Sedang Malam" : "Sedang Siang";
                tvLightValue.setText(String.format(Locale.getDefault(), "%.1f Lux • %s", lux, periodLabel));
                updateLuxGauge(lux);
            }
        } else if (type == Sensor.TYPE_MAGNETIC_FIELD) {
            if (lastMagnetAccuracy != event.accuracy) {
                applySensorAccuracy(type, event.accuracy);
            }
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

    private void updateLuxGauge(float lux) {
        latestGaugeLux = Math.max(0f, lux);
        if (!isAdded()) {
            return;
        }
        float fraction;
        String modeLabel;
        if (latestGaugeLux < 10f) {
            fraction = (latestGaugeLux / 10f) * (1f / 3f);
            modeLabel = "Mode Gelap";
        } else if (latestGaugeLux <= 80f) {
            fraction = (1f / 3f) + ((latestGaugeLux - 10f) / 70f) * (1f / 3f);
            modeLabel = "Zona Netral";
        } else {
            fraction = (2f / 3f) + Math.min(1f, (latestGaugeLux - 80f) / 320f) * (1f / 3f);
            modeLabel = "Mode Terang";
        }
        if (tvLuxModePill != null) {
            tvLuxModePill.setText(modeLabel);
        }
        if (tvLuxGaugeReading != null) {
            tvLuxGaugeReading.setText(String.format(Locale.getDefault(), "%.1f Lux", latestGaugeLux));
        }
        if (luxGaugeTrackContainer != null && viewLuxThumb != null) {
            int trackWidth = luxGaugeTrackContainer.getWidth();
            int thumbWidth = viewLuxThumb.getWidth();
            if (trackWidth > thumbWidth && thumbWidth > 0) {
                float maxTravel = trackWidth - thumbWidth;
                viewLuxThumb.setTranslationX(fraction * maxTravel);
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
        if (sensor != null) {
            applySensorAccuracy(sensor.getType(), accuracy);
        }
    }

    private void applySensorAccuracy(int sensorType, int accuracy) {
        TextView targetView = null;
        if (sensorType == Sensor.TYPE_ACCELEROMETER) {
            lastAccelAccuracy = accuracy;
            targetView = tvAccelStatus;
        } else if (sensorType == Sensor.TYPE_LIGHT) {
            lastLightAccuracy = accuracy;
            targetView = tvLightStatus;
        } else if (sensorType == Sensor.TYPE_MAGNETIC_FIELD) {
            lastMagnetAccuracy = accuracy;
            targetView = tvMagnetStatus;
        }
        if (targetView == null || !isAdded()) {
            return;
        }
        targetView.setText(formatSensorAccuracyLabel(accuracy));
        targetView.setTextColor(ContextCompat.getColor(requireContext(), getAccuracyColorRes(accuracy)));
    }

    public static String formatSensorAccuracyLabel(int accuracy) {
        switch (accuracy) {
            case SensorManager.SENSOR_STATUS_ACCURACY_HIGH:
                return "● Aktif • Akurasi: Tinggi";
            case SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM:
                return "● Aktif • Akurasi: Sedang";
            case SensorManager.SENSOR_STATUS_ACCURACY_LOW:
                return "● Aktif • Akurasi: Rendah";
            case SensorManager.SENSOR_STATUS_UNRELIABLE:
            case SensorManager.SENSOR_STATUS_NO_CONTACT:
                return "● Akurasi: Tidak Stabil";
            default:
                return "● Aktif / Siap";
        }
    }

    private static int getAccuracyColorRes(int accuracy) {
        switch (accuracy) {
            case SensorManager.SENSOR_STATUS_ACCURACY_HIGH:
            case SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM:
                return R.color.score_high;
            case SensorManager.SENSOR_STATUS_ACCURACY_LOW:
                return R.color.score_medium;
            default:
                return R.color.santap_danger;
        }
    }
}
