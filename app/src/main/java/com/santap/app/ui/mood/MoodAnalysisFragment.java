package com.santap.app.ui.mood;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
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
import com.santap.app.ai.model.ParsedMoodIntent;
import com.santap.app.ai.model.ScoredPlace;
import com.santap.app.data.SantapRepository;
import com.santap.app.data.SessionManager;
import com.santap.app.data.model.Place;
import com.santap.app.ui.common.AtmosphericShaderView;
import com.santap.app.ui.common.SantapMotion;
import com.santap.app.ui.detail.PlaceDetailActivity;

import java.util.Locale;
import java.util.Set;

/**
 * FITUR 1: Analisis Mood & Rekomendasi AI + Shake-to-SANTAP.
 * Terintegrasi dengan SantapAiEngine (Hybrid Gemini API + Offline Lexicon Fallback),
 * 36 POI Seed Surabaya, preferensi awal SessionManager, dan riwayat otomatis ke Fitur 4.
 */
public class MoodAnalysisFragment extends Fragment
        implements SensorEventListener, SantapRepository.WeatherContextListener {

    private static final float SHAKE_THRESHOLD_DELTA_G = 12.0f;
    private static final long SHAKE_DEBOUNCE_MS = 1000L;

    private SantapRepository repository;
    private SessionManager sessionManager;
    private PlaceRecommendationAdapter adapter;
    private TextInputEditText etAiPrompt;
    private MaterialButton btnSendPrompt;
    private TextView tvCity;
    private TextView tvWeatherSummary;
    private AtmosphericShaderView shaderHeaderMood;

    private MaterialCardView[] moodCards;
    private String selectedMood = "Lelah";
    private boolean isAnalyzing = false;

    private SensorManager sensorManager;
    private Sensor accelerometer;
    private long lastShakeTimeMs = 0L;
    private AlertDialog activeShakeDialog;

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
        sessionManager = new SessionManager(requireContext());
        repository.ensureAssetsSeedLoaded(requireContext());

        tvCity = view.findViewById(R.id.tvCity);
        tvWeatherSummary = view.findViewById(R.id.tvWeatherSummary);
        shaderHeaderMood = view.findViewById(R.id.shaderHeaderMood);
        etAiPrompt = view.findViewById(R.id.etAiPrompt);
        btnSendPrompt = view.findViewById(R.id.btnSendPrompt);
        View bannerShake = view.findViewById(R.id.bannerShake);
        RecyclerView rvRecommendations = view.findViewById(R.id.rvRecommendations);

        updateHeaderContext();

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
        adapter = new PlaceRecommendationAdapter(repository.getCulinaryPlacesSnapshot(), this::openPlaceDetail);
        rvRecommendations.setAdapter(adapter);

        btnSendPrompt.setOnClickListener(v -> runPromptMoodAnalysis());
        etAiPrompt.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND || actionId == EditorInfo.IME_ACTION_DONE) {
                runPromptMoodAnalysis();
                return true;
            }
            return false;
        });
        bannerShake.setOnClickListener(v -> triggerShakeAction());

        sensorManager = (SensorManager) requireContext().getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) {
            accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        }
    }

    private void updateHeaderContext() {
        if (tvCity != null) {
            tvCity.setText("Surabaya • " + repository.getCurrentDayNight());
        }
        if (tvWeatherSummary != null) {
            tvWeatherSummary.setText(repository.getCurrentWeatherSummary());
        }
        if (shaderHeaderMood != null) {
            shaderHeaderMood.setAtmosphere(repository.isCurrentRaining(), repository.isCurrentDay());
        }
    }

    private void bindMoodCard(MaterialCardView card, String moodLabel) {
        card.setOnClickListener(v -> {
            selectedMood = moodLabel;
            highlightMoodCard(card);
            SantapMotion.animateSelectionPop(card);
            // Jalur cepat emoji (< 300 ms, 0 panggilan API) sesuai SSOT ADR-002
            runHybridAnalysis(moodLabel, "", false);
        });
    }

    private void highlightMoodCard(MaterialCardView activeCard) {
        int soft = ContextCompat.getColor(requireContext(), R.color.santap_primary_soft);
        int surface = ContextCompat.getColor(requireContext(), R.color.santap_surface);
        int primary = ContextCompat.getColor(requireContext(), R.color.santap_primary);
        int border = ContextCompat.getColor(requireContext(), R.color.santap_border);
        float density = requireContext().getResources().getDisplayMetrics().density;
        int strokeSelectedPx = Math.max(2, Math.round(2f * density));
        int strokeNormalPx = Math.max(1, Math.round(1f * density));

        for (MaterialCardView card : moodCards) {
            boolean isSelected = card == activeCard;
            card.setCardBackgroundColor(isSelected ? soft : surface);
            card.setStrokeColor(isSelected ? primary : border);
            card.setStrokeWidth(isSelected ? strokeSelectedPx : strokeNormalPx);
        }
    }

    private void runPromptMoodAnalysis() {
        String prompt = etAiPrompt.getText() != null ? etAiPrompt.getText().toString().trim() : "";
        boolean allowOnlineLlm = !prompt.isEmpty() && isNetworkAvailable();
        runHybridAnalysis(selectedMood, prompt, allowOnlineLlm);
    }

    private void runHybridAnalysis(String mood, String prompt, boolean allowOnlineLlm) {
        if (isAnalyzing) {
            return;
        }
        isAnalyzing = true;
        if (btnSendPrompt != null) {
            btnSendPrompt.setEnabled(false);
        }
        if (allowOnlineLlm && !repository.isLocalMlModelLoaded()) {
            Toast.makeText(requireContext(), "Menganalisis perasaan & cuaca dengan Gemini AI...", Toast.LENGTH_SHORT).show();
        }

        String initialPrefCsv = getInitialFoodPrefCsv();
        repository.analyzeMoodAsync(mood, prompt, initialPrefCsv, allowOnlineLlm, result -> {
            Activity activity = getActivity();
            if (activity == null) {
                isAnalyzing = false;
                return;
            }
            activity.runOnUiThread(() -> {
                isAnalyzing = false;
                if (!isAdded() || getContext() == null || getView() == null) {
                    return;
                }
                if (btnSendPrompt != null) {
                    btnSendPrompt.setEnabled(true);
                }
                updateHeaderContext();
                if (adapter != null) {
                    adapter.submitPlaces(repository.getCulinaryPlacesSnapshot());
                }

                if (result != null && result.scoredPlaces != null && !result.scoredPlaces.isEmpty()) {
                    ScoredPlace top = result.scoredPlaces.get(0);
                    String modeLabel;
                    if (ParsedMoodIntent.SOURCE_LLM_API.equals(top.analysisSource)) {
                        modeLabel = "Gemini AI";
                    } else if (ParsedMoodIntent.SOURCE_LOCAL_ML.equals(top.analysisSource)) {
                        int confPct = result.intent != null ? Math.round(result.intent.confidence * 100f) : 0;
                        modeLabel = "ML Kaggle " + confPct + "%";
                    } else {
                        modeLabel = "Offline AI";
                    }
                    String latencyLabel = result.elapsedMs >= 1000
                            ? String.format(Locale.ROOT, "%.1f dtk", result.elapsedMs / 1000.0)
                            : result.elapsedMs + " ms";
                    String msg = String.format(
                            Locale.ROOT,
                            "%s (%s) • Top #1: %s (%d%%)",
                            modeLabel,
                            latencyLabel,
                            top.place.getName(),
                            Math.round(top.totalScore)
                    );
                    Toast.makeText(getContext(), msg, Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private void triggerShakeAction() {
        repository.triggerShakeRecommendationAsync(result -> {
            Activity activity = getActivity();
            if (activity == null || result == null || result.scoredPlaces == null || result.scoredPlaces.isEmpty()) {
                return;
            }
            activity.runOnUiThread(() -> {
                if (!isAdded() || getContext() == null || getView() == null || activity.isFinishing()) {
                    return;
                }
                if (adapter != null) {
                    adapter.submitPlaces(repository.getCulinaryPlacesSnapshot());
                }
                if (activeShakeDialog != null && activeShakeDialog.isShowing()) {
                    activeShakeDialog.dismiss();
                }
                Place top = result.scoredPlaces.get(0).place;
                activeShakeDialog = new AlertDialog.Builder(getContext())
                        .setTitle("Shake Terdeteksi!")
                        .setMessage(String.format(Locale.getDefault(),
                                "Rekomendasi AI diacak ulang & direset.\nPilihan #1: %s (%d%% • %s)",
                                top.getName(), top.getAiScore(), top.getFormattedDistance()))
                        .setPositiveButton("OK", null)
                        .setNeutralButton("Lihat Detail", (d, w) -> openPlaceDetail(top))
                        .show();
            });
        });
    }

    private String getInitialFoodPrefCsv() {
        if (sessionManager == null) {
            return "";
        }
        Set<String> prefs = sessionManager.getInitialPrefs();
        if (prefs == null || prefs.isEmpty()) {
            return "";
        }
        return TextUtils.join(",", prefs);
    }

    private boolean isNetworkAvailable() {
        Context ctx = getContext();
        if (ctx == null) {
            return false;
        }
        ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) {
            return false;
        }
        Network activeNetwork = cm.getActiveNetwork();
        if (activeNetwork == null) {
            return false;
        }
        NetworkCapabilities caps = cm.getNetworkCapabilities(activeNetwork);
        return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    private void openPlaceDetail(Place place) {
        Intent intent = new Intent(requireContext(), PlaceDetailActivity.class);
        intent.putExtra(PlaceDetailActivity.EXTRA_PLACE_ID, place.getId());
        startActivity(intent);
    }

    @Override
    public void onWeatherContextUpdated() {
        if (!isAdded() || getView() == null) {
            return;
        }
        updateHeaderContext();
        if (repository != null && adapter != null) {
            repository.recalculateDistancesKeepingOrder();
            adapter.submitPlaces(repository.getCulinaryPlacesSnapshot());
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (repository != null) {
            repository.addWeatherListener(this);
            repository.refreshWeatherAsync(requireContext(), false);
        }
        if (repository != null && adapter != null) {
            updateHeaderContext();
            repository.recalculateDistancesKeepingOrder();
            adapter.submitPlaces(repository.getCulinaryPlacesSnapshot());
        }
        if (sensorManager != null && accelerometer != null) {
            sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_UI);
        }
        if (repository != null && repository.consumePendingShakeTestInAi()) {
            lastShakeTimeMs = System.currentTimeMillis();
            View root = getView();
            if (root != null) {
                root.post(this::triggerShakeAction);
            } else {
                triggerShakeAction();
            }
        }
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
    public void onDestroyView() {
        if (activeShakeDialog != null && activeShakeDialog.isShowing()) {
            activeShakeDialog.dismiss();
        }
        activeShakeDialog = null;
        super.onDestroyView();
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
