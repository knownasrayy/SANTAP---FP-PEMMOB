package com.santap.app.ui.mood;

import android.content.Context;
import android.content.Intent;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.textfield.TextInputEditText;
import com.santap.app.R;
import com.santap.app.data.SantapRepository;
import com.santap.app.data.model.AiHistoryItem;
import com.santap.app.data.model.Place;
import com.santap.app.ui.detail.PlaceDetailActivity;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MoodAnalysisFragment extends Fragment implements SensorEventListener {

    private static final float SHAKE_THRESHOLD_DELTA_G = 12.0f;
    private static final long SHAKE_DEBOUNCE_MS = 1000L;

    private SantapRepository repository;
    private PlaceRecommendationAdapter adapter;
    private TextInputEditText etAiPrompt;
    private TextView tvCity;
    private TextView tvWeatherSummary;

    private MaterialCardView[] moodCards;
    private String selectedMood = "Lelah";

    private SensorManager sensorManager;
    private Sensor accelerometer;
    private long lastShakeTimeMs = 0L;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_mood_analysis, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        repository = SantapRepository.getInstance();

        tvCity = view.findViewById(R.id.tvCity);
        tvWeatherSummary = view.findViewById(R.id.tvWeatherSummary);
        etAiPrompt = view.findViewById(R.id.etAiPrompt);
        MaterialButton btnSendPrompt = view.findViewById(R.id.btnSendPrompt);
        View bannerShake = view.findViewById(R.id.bannerShake);
        RecyclerView rvRecommendations = view.findViewById(R.id.rvRecommendations);

        tvCity.setText("Surabaya • " + repository.getCurrentDayNight());
        tvWeatherSummary.setText(repository.getCurrentWeatherSummary());

        MaterialCardView btnStres = view.findViewById(R.id.btnMoodStres);
        MaterialCardView btnLelah = view.findViewById(R.id.btnMoodLelah);
        MaterialCardView btnSenang = view.findViewById(R.id.btnMoodSenang);
        MaterialCardView btnHemat = view.findViewById(R.id.btnMoodHemat);
        MaterialCardView btnLapar = view.findViewById(R.id.btnMoodLapar);
        moodCards = new MaterialCardView[]{btnStres, btnLelah, btnSenang, btnHemat, btnLapar};

        bindMoodCard(btnStres, "Stres");
        bindMoodCard(btnLelah, "Lelah");
        bindMoodCard(btnSenang, "Senang");
        bindMoodCard(btnHemat, "Hemat");
        bindMoodCard(btnLapar, "Lapar");
        highlightMoodCard(btnLelah);

        rvRecommendations.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new PlaceRecommendationAdapter(repository.getPlaces(), this::openPlaceDetail);
        rvRecommendations.setAdapter(adapter);

        btnSendPrompt.setOnClickListener(v -> runMoodAnalysis());
        bannerShake.setOnClickListener(v -> triggerShakeAction());

        sensorManager = (SensorManager) requireContext().getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) {
            accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        }
    }

    private void bindMoodCard(MaterialCardView card, String moodLabel) {
        card.setOnClickListener(v -> {
            selectedMood = moodLabel;
            highlightMoodCard(card);
            runMoodAnalysis();
        });
    }

    private void highlightMoodCard(MaterialCardView activeCard) {
        int soft = ContextCompat.getColor(requireContext(), R.color.santap_primary_soft);
        int surface = ContextCompat.getColor(requireContext(), R.color.santap_surface);
        int primary = ContextCompat.getColor(requireContext(), R.color.santap_primary);
        int border = ContextCompat.getColor(requireContext(), R.color.santap_border);

        for (MaterialCardView card : moodCards) {
            boolean isSelected = card == activeCard;
            card.setCardBackgroundColor(isSelected ? soft : surface);
            card.setStrokeColor(isSelected ? primary : border);
            card.setStrokeWidth(isSelected ? 4 : 2);
        }
    }

    private void runMoodAnalysis() {
        String prompt = etAiPrompt.getText() != null ? etAiPrompt.getText().toString().trim() : "";
        repository.shuffleAndScoreForMood(selectedMood, prompt);
        adapter.notifyDataSetChanged();

        if (!repository.getPlaces().isEmpty()) {
            Place top = repository.getPlaces().get(0);
            String timeStr = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
            String inputLabel = prompt.isEmpty() ? selectedMood : selectedMood + " • \"" + prompt + "\"";
            repository.addAiHistory(new AiHistoryItem(
                    "Hari ini, " + timeStr,
                    inputLabel,
                    repository.getCurrentWeatherSummary() + " • " + repository.getCurrentDayNight(),
                    top.getName(),
                    top.getAiScore()
            ));
        }
        Toast.makeText(requireContext(), "Rekomendasi diperbarui untuk mood: " + selectedMood, Toast.LENGTH_SHORT).show();
    }

    private void triggerShakeAction() {
        repository.randomizeRecommendations();
        adapter.notifyDataSetChanged();
        if (repository.getPlaces().isEmpty()) return;

        Place top = repository.getPlaces().get(0);
        new AlertDialog.Builder(requireContext())
                .setTitle("Shake-to-SANTAP! Pilihan #1")
                .setMessage(top.getName() + " (" + top.getAiScore() + "%)\n\n"
                        + top.getAiReason() + "\nJarak: " + top.getFormattedDistance())
                .setPositiveButton("Lihat Detail & Kompas", (d, w) -> openPlaceDetail(top))
                .setNegativeButton("Acak Lagi", (d, w) -> triggerShakeAction())
                .setNeutralButton("Tutup", null)
                .show();
    }

    private void openPlaceDetail(Place place) {
        Intent intent = new Intent(requireContext(), PlaceDetailActivity.class);
        intent.putExtra(PlaceDetailActivity.EXTRA_PLACE_ID, place.getId());
        startActivity(intent);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (repository != null && adapter != null) {
            repository.recalculateDistances();
            adapter.notifyDataSetChanged();
        }
        if (sensorManager != null && accelerometer != null) {
            sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_UI);
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() != Sensor.TYPE_ACCELEROMETER) return;
        float x = event.values[0];
        float y = event.values[1];
        float z = event.values[2];
        double magnitude = Math.sqrt(x * x + y * y + z * z);
        double deltaG = Math.abs(magnitude - 9.81);
        long now = System.currentTimeMillis();
        if (deltaG > SHAKE_THRESHOLD_DELTA_G && (now - lastShakeTimeMs) >= SHAKE_DEBOUNCE_MS) {
            lastShakeTimeMs = now;
            triggerShakeAction();
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        // No-op
    }
}
