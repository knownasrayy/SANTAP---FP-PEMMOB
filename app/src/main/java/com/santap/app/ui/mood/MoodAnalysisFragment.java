package com.santap.app.ui.mood;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputEditText;
import com.santap.app.R;
import com.santap.app.ai.model.ScoredPlace;
import com.santap.app.data.SantapRepository;
import com.santap.app.data.SessionManager;
import com.santap.app.data.model.Place;
import com.santap.app.ui.common.AiInteractiveFeedback;
import com.santap.app.ui.common.AtmosphericShaderView;
import com.santap.app.ui.common.MoodVisualPalette;
import com.santap.app.ui.common.PlacePhotoResolver;
import com.santap.app.ui.common.SantapMotion;
import com.santap.app.ui.detail.PlaceDetailActivity;
import com.santap.app.ui.main.MainActivity;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * FITUR 1: Analisis Mood & Rekomendasi AI + Shake-to-SANTAP.
 * Terintegrasi dengan SantapAiEngine (Hybrid Gemini API + ML Kaggle + Offline Lexicon Fallback),
 * 36 POI Seed Surabaya, Quick-Prompt Chips, M3 Shake Bottom Sheet, dan riwayat otomatis ke Fitur 4.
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
    private TextView tvWeatherSubDetail;
    private TextView tvPoiCount;
    private TextView tvMoodSectionHint;
    private AtmosphericShaderView shaderHeaderMood;

    private MaterialCardView[] moodCards;
    private String[] moodLabels;
    private String selectedMood = "Lelah";
    private boolean isAnalyzing = false;

    private SensorManager sensorManager;
    private Sensor accelerometer;
    private long lastShakeTimeMs = 0L;
    private BottomSheetDialog activeShakeSheet;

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
        tvWeatherSubDetail = view.findViewById(R.id.tvWeatherSubDetail);
        tvPoiCount = view.findViewById(R.id.tvPoiCount);
        tvMoodSectionHint = view.findViewById(R.id.tvMoodSectionHint);
        shaderHeaderMood = view.findViewById(R.id.shaderHeaderMood);
        etAiPrompt = view.findViewById(R.id.etAiPrompt);
        btnSendPrompt = view.findViewById(R.id.btnSendPrompt);
        View bannerShake = view.findViewById(R.id.bannerShake);
        View btnHeroRefreshWeather = view.findViewById(R.id.btnHeroRefreshWeather);
        View btnHeroOpenMap = view.findViewById(R.id.btnHeroOpenMap);
        RecyclerView rvRecommendations = view.findViewById(R.id.rvRecommendations);

        selectedMood = repository.getActiveMood();
        updateHeaderContext();

        if (btnHeroRefreshWeather != null) {
            btnHeroRefreshWeather.setOnClickListener(v -> {
                SantapMotion.animateSelectionPop(btnHeroRefreshWeather);
                repository.refreshWeatherAsync(requireContext(), true);
                showMoodSnackbar("Memperbarui informasi cuaca sekitar...");
            });
        }
        if (btnHeroOpenMap != null) {
            btnHeroOpenMap.setOnClickListener(v -> {
                SantapMotion.animateSelectionPop(btnHeroOpenMap);
                if (getActivity() instanceof MainActivity) {
                    ((MainActivity) getActivity()).switchToTab(R.id.nav_map);
                }
            });
        }

        MaterialCardView btnStres = view.findViewById(R.id.btnMoodStres);
        MaterialCardView btnLelah = view.findViewById(R.id.btnMoodLelah);
        MaterialCardView btnSenang = view.findViewById(R.id.btnMoodSenang);
        MaterialCardView btnHemat = view.findViewById(R.id.btnMoodHemat);
        MaterialCardView btnLapar = view.findViewById(R.id.btnMoodLapar);
        moodCards = new MaterialCardView[]{btnStres, btnLelah, btnSenang, btnHemat, btnLapar};
        moodLabels = new String[]{"Stres", "Lelah", "Senang", "Hemat", "Lapar"};

        bindMoodCard(btnStres, "Stres");
        bindMoodCard(btnLelah, "Lelah");
        bindMoodCard(btnSenang, "Senang");
        bindMoodCard(btnHemat, "Hemat");
        bindMoodCard(btnLapar, "Lapar");
        syncMoodVisualTheme();

        bindQuickPromptChip(view.findViewById(R.id.chipQuickCafe), "cafe tenang wifi ac buat nugas");
        bindQuickPromptChip(view.findViewById(R.id.chipQuickSoup), "makanan berkuah hangat murah");
        bindQuickPromptChip(view.findViewById(R.id.chipQuickFresh), "minuman es segar di tempat adem ac");
        bindQuickPromptChip(view.findViewById(R.id.chipQuickBudget), "warung hemat porsi kenyang dekat sini");

        rvRecommendations.setLayoutManager(new LinearLayoutManager(requireContext()));
        List<Place> initialPlaces = repository.getCulinaryPlacesSnapshot();
        updatePoiCountBadge(initialPlaces.size());
        adapter = new PlaceRecommendationAdapter(
                initialPlaces,
                this::openPlaceDetail,
                place -> {
                    repository.setPlaceFavorite(place, !place.isFavorite());
                    if (isAdded() && getContext() != null) {
                        Toast.makeText(
                                getContext(),
                                place.isFavorite() ? "Disimpan ke Favorit" : "Dihapus dari Favorit",
                                Toast.LENGTH_SHORT
                        ).show();
                    }
                }
        );
        rvRecommendations.setAdapter(adapter);
        adapter.setActiveMood(selectedMood);

        btnSendPrompt.setOnClickListener(v -> {
            SantapMotion.animateSelectionPop(btnSendPrompt);
            runPromptMoodAnalysis();
        });
        etAiPrompt.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND || actionId == EditorInfo.IME_ACTION_DONE) {
                runPromptMoodAnalysis();
                return true;
            }
            return false;
        });
        bannerShake.setOnClickListener(v -> {
            SantapMotion.animateSelectionPop(bannerShake);
            triggerShakeAction(14.2);
        });

        sensorManager = (SensorManager) requireContext().getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) {
            accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        }
    }

    private void bindQuickPromptChip(@Nullable View chipView, String promptText) {
        if (!(chipView instanceof Chip)) {
            return;
        }
        chipView.setOnClickListener(v -> {
            SantapMotion.animateSelectionPop(chipView);
            if (etAiPrompt != null) {
                etAiPrompt.setText(promptText);
                etAiPrompt.setSelection(promptText.length());
            }
            runPromptMoodAnalysis();
        });
    }

    private void updateHeaderContext() {
        if (tvCity != null) {
            tvCity.setText("Surabaya • " + repository.getCurrentDayNight());
        }
        if (tvWeatherSummary != null) {
            tvWeatherSummary.setText(repository.getCurrentWeatherSummary());
        }
        if (tvWeatherSubDetail != null) {
            String hint = repository.isCurrentRaining()
                    ? "Cocok kuah hangat & ruang indoor"
                    : "Cocok indoor adem atau sajian segar";
            tvWeatherSubDetail.setText(String.format(
                    Locale.getDefault(),
                    "Kelembapan %d%% • %s",
                    repository.getCurrentHumidity(),
                    hint
            ));
        }
        if (shaderHeaderMood != null) {
            shaderHeaderMood.setMoodAtmosphere(selectedMood, repository.isCurrentRaining(), repository.isCurrentDay());
        }
    }

    private void syncMoodVisualTheme() {
        if (!isAdded() || getContext() == null) {
            return;
        }
        boolean isNight = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        MoodVisualPalette.PaletteSpec palette = MoodVisualPalette.forMood(selectedMood, isNight);
        MaterialCardView targetCard = findMoodCardFor(selectedMood);
        if (targetCard != null) {
            highlightMoodCard(targetCard, palette);
        }
        if (shaderHeaderMood != null && repository != null) {
            shaderHeaderMood.setMoodAtmosphere(selectedMood, repository.isCurrentRaining(), repository.isCurrentDay());
        }
        if (tvMoodSectionHint != null) {
            tvMoodSectionHint.setText(palette.moodBannerHint);
        }
        if (btnSendPrompt != null) {
            btnSendPrompt.setBackgroundTintList(ColorStateList.valueOf(palette.accentColor));
        }
        if (tvPoiCount != null) {
            tvPoiCount.setTextColor(palette.accentColor);
        }
        if (adapter != null) {
            adapter.setActiveMood(selectedMood);
        }
    }

    @Nullable
    private MaterialCardView findMoodCardFor(@Nullable String moodLabel) {
        if (moodCards == null || moodLabels == null) {
            return null;
        }
        String target = moodLabel != null ? moodLabel.trim() : "Lelah";
        for (int i = 0; i < moodLabels.length; i++) {
            if (moodLabels[i].equalsIgnoreCase(target)) {
                return moodCards[i];
            }
        }
        return moodCards.length > 1 ? moodCards[1] : null;
    }

    private void updatePoiCountBadge(int count) {
        if (tvPoiCount != null) {
            tvPoiCount.setText(count + " Tempat Sekitar");
        }
    }

    private void bindMoodCard(MaterialCardView card, String moodLabel) {
        card.setOnClickListener(v -> {
            selectedMood = moodLabel;
            if (repository != null) {
                repository.setActiveMood(moodLabel);
            }
            syncMoodVisualTheme();
            SantapMotion.animateSelectionPop(card);
            // Jalur cepat emoji (< 300 ms, 0 panggilan API) sesuai SSOT ADR-002
            runHybridAnalysis(moodLabel, "", false);
        });
    }

    private void highlightMoodCard(MaterialCardView activeCard, MoodVisualPalette.PaletteSpec palette) {
        int surface = ContextCompat.getColor(requireContext(), R.color.santap_surface);
        int border = ContextCompat.getColor(requireContext(), R.color.santap_border);
        float density = requireContext().getResources().getDisplayMetrics().density;
        int strokeSelectedPx = Math.max(2, Math.round(2f * density));
        int strokeNormalPx = Math.max(1, Math.round(1f * density));

        for (MaterialCardView card : moodCards) {
            boolean isSelected = card == activeCard;
            card.setCardBackgroundColor(isSelected ? palette.accentSoftColor : surface);
            card.setStrokeColor(isSelected ? palette.accentColor : border);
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
            showMoodSnackbar("Mencari rekomendasi paling pas untukmu...");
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
                selectedMood = repository.getActiveMood();
                syncMoodVisualTheme();
                updateHeaderContext();
                List<Place> updated = repository.getCulinaryPlacesSnapshot();
                updatePoiCountBadge(updated.size());
                if (adapter != null) {
                    adapter.submitPlaces(updated);
                }

                if (result != null && result.scoredPlaces != null && !result.scoredPlaces.isEmpty()) {
                    ScoredPlace top = result.scoredPlaces.get(0);
                    String msg = String.format(
                            Locale.ROOT,
                            "✦ Pilihan terbaik untuk mood %s: %s (%d%% cocok)",
                            selectedMood,
                            top.place.getName(),
                            Math.round(top.totalScore)
                    );
                    showMoodSnackbar(msg);
                }
            });
        });
    }

    private void triggerShakeAction(double deltaG) {
        repository.triggerShakeRecommendationAsync(result -> {
            Activity activity = getActivity();
            if (activity == null || result == null || result.scoredPlaces == null || result.scoredPlaces.isEmpty()) {
                return;
            }
            activity.runOnUiThread(() -> {
                if (!isAdded() || getContext() == null || getView() == null || activity.isFinishing()) {
                    return;
                }
                List<Place> updated = repository.getCulinaryPlacesSnapshot();
                updatePoiCountBadge(updated.size());
                if (adapter != null) {
                    adapter.submitPlaces(updated);
                }
                Place top = result.scoredPlaces.get(0).place;
                showShakeBottomSheet(top, deltaG);
            });
        });
    }

    private void showShakeBottomSheet(Place top, double deltaG) {
        Context ctx = getContext();
        if (ctx == null || !isAdded()) {
            return;
        }
        if (activeShakeSheet != null && activeShakeSheet.isShowing()) {
            activeShakeSheet.dismiss();
        }
        BottomSheetDialog sheet = new BottomSheetDialog(ctx);
        View sheetView = LayoutInflater.from(ctx).inflate(R.layout.bottom_sheet_shake_result, null);
        sheet.setContentView(sheetView);

        TextView tvDelta = sheetView.findViewById(R.id.tvShakeDeltaBadge);
        ImageView ivShakePhoto = sheetView.findViewById(R.id.ivShakePhoto);
        MaterialCardView cardScore = sheetView.findViewById(R.id.cardShakeScore);
        TextView tvScore = sheetView.findViewById(R.id.tvShakeScore);
        TextView tvName = sheetView.findViewById(R.id.tvShakePlaceName);
        TextView tvMeta = sheetView.findViewById(R.id.tvShakePlaceMeta);
        TextView tvReason = sheetView.findViewById(R.id.tvShakePlaceReason);
        View cardSpotlight = sheetView.findViewById(R.id.cardShakeSpotlight);
        MaterialButton btnReroll = sheetView.findViewById(R.id.btnShakeReroll);
        MaterialButton btnOpenDetail = sheetView.findViewById(R.id.btnShakeOpenDetail);

        if (ivShakePhoto != null) {
            ivShakePhoto.setImageResource(PlacePhotoResolver.resolvePhotoRes(top));
        }
        tvDelta.setText("⚡  PILIHAN ACAK INSTAN");
        int score = top.getAiScore();
        String scoreLabel = score >= 75 ? "Sangat Cocok" : (score >= 50 ? "Cukup Cocok" : "Alternatif");
        int scoreColorRes = score >= 75 ? R.color.score_high : (score >= 50 ? R.color.score_medium : R.color.score_low);
        cardScore.setCardBackgroundColor(ContextCompat.getColor(ctx, scoreColorRes));
        tvScore.setText("✦ " + score + "% " + scoreLabel);
        tvName.setText(top.getName());

        String indoorTag = top.isHasAc() ? "Indoor ber-AC" : (top.isIndoor() ? "Indoor" : "Outdoor");
        tvMeta.setText(top.getCategory() + " • " + top.getFormattedDistance() + " • " + indoorTag + " • " + top.getPriceTierLabel());
        tvReason.setText("✦ " + top.getAiReason());

        btnReroll.setOnClickListener(v -> {
            SantapMotion.animateSelectionPop(btnReroll);
            triggerShakeAction(13.8);
        });
        btnOpenDetail.setOnClickListener(v -> {
            sheet.dismiss();
            openPlaceDetail(top);
        });

        activeShakeSheet = sheet;
        sheet.show();
        SantapMotion.animateHeroEntrance(cardSpotlight, 60L);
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

    private void showMoodSnackbar(String message) {
        View root = getView();
        if (root == null || !isAdded() || getContext() == null) {
            return;
        }
        boolean isNight = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        MoodVisualPalette.PaletteSpec palette = MoodVisualPalette.forMood(selectedMood, isNight);
        Snackbar sb = Snackbar.make(root, message, Snackbar.LENGTH_SHORT);
        sb.setBackgroundTint(palette.accentDeepColor);
        sb.setTextColor(android.graphics.Color.WHITE);
        sb.setTextMaxLines(3);
        sb.show();
    }

    private void openPlaceDetail(Place place) {
        if (!isAdded() || getContext() == null) {
            return;
        }
        View root = getView();
        if (root != null) {
            root.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        }
        Intent intent = new Intent(requireContext(), PlaceDetailActivity.class);
        intent.putExtra(PlaceDetailActivity.EXTRA_PLACE_ID, place.getId());
        intent.putExtra(PlaceDetailActivity.EXTRA_SHOW_AI_FEEDBACK, true);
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
            List<Place> updated = repository.getCulinaryPlacesSnapshot();
            updatePoiCountBadge(updated.size());
            adapter.submitPlaces(updated);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (repository != null) {
            selectedMood = repository.getActiveMood();
            syncMoodVisualTheme();
            repository.addWeatherListener(this);
            repository.refreshWeatherAsync(requireContext(), false);
        }
        if (repository != null && adapter != null) {
            updateHeaderContext();
            repository.recalculateDistancesKeepingOrder();
            List<Place> updated = repository.getCulinaryPlacesSnapshot();
            updatePoiCountBadge(updated.size());
            adapter.submitPlaces(updated);
        }
        if (sensorManager != null && accelerometer != null) {
            sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_UI);
        }
        if (repository != null && repository.consumePendingShakeTestInAi()) {
            lastShakeTimeMs = System.currentTimeMillis();
            View root = getView();
            if (root != null) {
                root.post(() -> triggerShakeAction(14.2));
            } else {
                triggerShakeAction(14.2);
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
        if (activeShakeSheet != null && activeShakeSheet.isShowing()) {
            activeShakeSheet.dismiss();
        }
        activeShakeSheet = null;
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
            triggerShakeAction(deltaG);
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        // No-op
    }
}
