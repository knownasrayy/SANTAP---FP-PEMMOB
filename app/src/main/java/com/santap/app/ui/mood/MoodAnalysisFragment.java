package com.santap.app.ui.mood;

import android.app.Activity;
import android.content.ActivityNotFoundException;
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
import android.os.SystemClock;
import android.speech.RecognizerIntent;
import android.text.TextUtils;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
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
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputEditText;
import com.santap.app.R;
import com.santap.app.data.SantapRepository;
import com.santap.app.data.SessionManager;
import com.santap.app.data.model.Place;
import com.santap.app.data.remote.LlmRequestResponse;
import com.santap.app.sensor.ShakeDetector;
import com.santap.app.ui.common.AiInteractiveFeedback;
import com.santap.app.ui.common.AtmosphericShaderView;
import com.santap.app.ui.common.MoodVisualPalette;
import com.santap.app.ui.common.PlacePhotoResolver;
import com.santap.app.ui.common.SantapMotion;
import com.santap.app.ui.common.SharePlaceHelper;
import com.santap.app.ui.detail.PlaceDetailActivity;
import com.santap.app.ui.main.MainActivity;

import java.util.ArrayList;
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

    private SensorManager sensorManager;
    private Sensor accelerometer;
    private final ShakeDetector shakeDetector = new ShakeDetector();
    private BottomSheetDialog activeShakeSheet;
    private View activeShakeSheetView;
    private boolean isShakeInFlight = false;
    private long shakeInFlightSinceMs = 0L;

    private SantapRepository repository;
    private SessionManager sessionManager;
    private PlaceRecommendationAdapter adapter;
    private TextInputEditText etAiPrompt;
    private MaterialButton btnVoicePrompt;
    private MaterialButton btnSendPrompt;
    private TextView tvCity;
    private TextView tvWeatherSummary;
    private TextView tvWeatherSubDetail;
    private TextView tvPoiCount;
    private TextView tvMoodSectionHint;
    private AtmosphericShaderView shaderHeaderMood;
    private MaterialCardView cardAiAssistantReply;
    private ImageView ivAiReplySparkle;
    private TextView tvAiReplyBadge;
    private TextView tvAiConnectionStatus;
    private TextView tvPersonalTasteBadge;
    private ProgressBar pbAiThinking;
    private TextView btnResetAiChat;
    private TextView tvAiAssistantReply;
    private View hsvAiFollowUps;
    private ChipGroup cgAiFollowUps;

    private final ActivityResultLauncher<Intent> voiceInputLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                    ArrayList<String> spoken = result.getData().getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                    if (spoken != null && !spoken.isEmpty() && spoken.get(0) != null) {
                        String voiceText = spoken.get(0).trim();
                        if (!voiceText.isEmpty()) {
                            if (etAiPrompt != null) {
                                etAiPrompt.setText(voiceText);
                                etAiPrompt.setSelection(voiceText.length());
                            }
                            runPromptMoodAnalysis();
                        }
                    }
                }
            }
    );

    private MaterialCardView[] moodCards;
    private String[] moodLabels;
    private String selectedMood = "Lelah";
    private boolean isAnalyzing = false;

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
        cardAiAssistantReply = view.findViewById(R.id.cardAiAssistantReply);
        ivAiReplySparkle = view.findViewById(R.id.ivAiReplySparkle);
        tvAiReplyBadge = view.findViewById(R.id.tvAiReplyBadge);
        tvAiConnectionStatus = view.findViewById(R.id.tvAiConnectionStatus);
        tvPersonalTasteBadge = view.findViewById(R.id.tvPersonalTasteBadge);
        pbAiThinking = view.findViewById(R.id.pbAiThinking);
        btnResetAiChat = view.findViewById(R.id.btnResetAiChat);
        tvAiAssistantReply = view.findViewById(R.id.tvAiAssistantReply);
        hsvAiFollowUps = view.findViewById(R.id.hsvAiFollowUps);
        cgAiFollowUps = view.findViewById(R.id.cgAiFollowUps);
        etAiPrompt = view.findViewById(R.id.etAiPrompt);
        btnVoicePrompt = view.findViewById(R.id.btnVoicePrompt);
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

        if (btnVoicePrompt != null) {
            btnVoicePrompt.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                SantapMotion.animateSelectionPop(btnVoicePrompt);
                launchVoiceMoodInput();
            });
        }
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
            triggerShakeAction(true);
        });

        if (btnResetAiChat != null) {
            btnResetAiChat.setOnClickListener(v -> {
                repository.resetAiConversationMemory();
                if (etAiPrompt != null) {
                    etAiPrompt.setText("");
                }
                btnResetAiChat.setVisibility(View.GONE);
                if (hsvAiFollowUps != null) {
                    hsvAiFollowUps.setVisibility(View.GONE);
                }
                if (tvAiAssistantReply != null) {
                    tvAiAssistantReply.setText("Obrolan dimulai ulang! Pilih mood atau ceritakan lagi kamu lagi pengen makan apa hari ini.");
                }
            });
        }

        LlmRequestResponse.InteractiveAiResponse cachedReply = repository.getLatestInteractiveAiResponse();
        updateAiStatusAndTasteBadges(cachedReply != null ? cachedReply.fromLiveGemini
                : (isNetworkAvailable() && repository.isLiveGeminiConfigured()));
        if (cachedReply != null && !cachedReply.assistantReply.isEmpty()) {
            renderInteractiveAiReply(cachedReply);
        } else if (isNetworkAvailable() && repository.isLiveGeminiConfigured()) {
            // Langsung hidupkan balasan Gemini untuk mood & cuaca awal agar kartu pertama tidak terasa template
            runHybridAnalysis(selectedMood, "", false);
        }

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
        if (cardAiAssistantReply != null) {
            cardAiAssistantReply.setStrokeColor(palette.accentColor);
        }
        if (ivAiReplySparkle != null) {
            ivAiReplySparkle.setImageTintList(ColorStateList.valueOf(palette.accentColor));
        }
        if (tvAiReplyBadge != null) {
            tvAiReplyBadge.setTextColor(palette.accentColor);
        }
        if (btnVoicePrompt != null) {
            btnVoicePrompt.setIconTint(ColorStateList.valueOf(palette.accentColor));
            btnVoicePrompt.setStrokeColor(ColorStateList.valueOf(palette.accentColor));
            btnVoicePrompt.setBackgroundTintList(ColorStateList.valueOf(palette.accentSoftColor));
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
        boolean onlineNow = isNetworkAvailable();
        showAiThinkingState(mood, prompt, onlineNow);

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

                // Tahap 2 (Retrieval + Gemini Generation): minta Gemini merangkai balasan personal,
                // alasan unik tiap rekomendasi, dan 3 chip lanjutan obrolan secara real-time!
                if (result != null && result.scoredPlaces != null && !result.scoredPlaces.isEmpty()) {
                    repository.generateInteractiveAiReplyAsync(
                            selectedMood,
                            prompt,
                            initialPrefCsv,
                            result,
                            onlineNow,
                            interactiveResponse -> {
                                Activity host = getActivity();
                                if (host == null) return;
                                host.runOnUiThread(() -> {
                                    if (!isAdded() || getContext() == null || getView() == null) {
                                        return;
                                    }
                                    renderInteractiveAiReply(interactiveResponse);
                                    if (adapter != null) {
                                        adapter.submitPlaces(repository.getCulinaryPlacesSnapshot());
                                    }
                                });
                            }
                    );
                } else {
                    hideAiThinkingState();
                }
            });
        });
    }

    private void launchVoiceMoodInput() {
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID");
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Ceritakan mood & selera makanmu...");
        try {
            voiceInputLauncher.launch(intent);
        } catch (ActivityNotFoundException e) {
            showMoodSnackbar("Input suara belum tersedia di perangkat ini, silakan ketik langsung ya.");
        }
    }

    private void updateAiStatusAndTasteBadges(boolean isLiveAi) {
        if (!isAdded() || getContext() == null) {
            return;
        }
        if (tvAiConnectionStatus != null) {
            boolean online = isNetworkAvailable();
            boolean activeLive = online && isLiveAi && repository != null && repository.isLiveGeminiConfigured();
            if (activeLive) {
                tvAiConnectionStatus.setText("● AI Live");
                tvAiConnectionStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.score_high));
                tvAiConnectionStatus.setBackgroundTintList(
                        ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.score_high_soft)));
            } else {
                tvAiConnectionStatus.setText("● Mode Offline");
                tvAiConnectionStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.score_medium));
                tvAiConnectionStatus.setBackgroundTintList(
                        ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.score_medium_soft)));
            }
        }
        if (tvPersonalTasteBadge != null && repository != null) {
            String tasteSummary = repository.getPersonalTasteSummary();
            if (tasteSummary != null && !tasteSummary.isEmpty()) {
                tvPersonalTasteBadge.setText("✦ Disesuaikan seleramu: " + tasteSummary);
                tvPersonalTasteBadge.setVisibility(View.VISIBLE);
            } else {
                tvPersonalTasteBadge.setVisibility(View.GONE);
            }
        }
    }

    private void showAiThinkingState(String mood, String prompt, boolean onlineNow) {
        updateAiStatusAndTasteBadges(onlineNow);
        if (pbAiThinking != null) {
            pbAiThinking.setVisibility(View.VISIBLE);
        }
        if (tvAiReplyBadge != null) {
            tvAiReplyBadge.setText("SANTAP AI • MENGETIK...");
        }
        if (tvAiAssistantReply != null) {
            if (onlineNow && repository != null && repository.isLiveGeminiConfigured()) {
                String topic = (prompt != null && !prompt.trim().isEmpty())
                        ? "\"" + prompt.trim() + "\""
                        : "mood " + (mood != null ? mood : selectedMood);
                tvAiAssistantReply.setText("Lagi mikirin rekomendasi paling pas untuk " + topic + "...");
            } else {
                tvAiAssistantReply.setText("Menyesuaikan rekomendasi kuliner untukmu...");
            }
        }
        if (hsvAiFollowUps != null) {
            hsvAiFollowUps.setVisibility(View.GONE);
        }
    }

    private void hideAiThinkingState() {
        if (pbAiThinking != null) {
            pbAiThinking.setVisibility(View.GONE);
        }
        if (tvAiReplyBadge != null) {
            tvAiReplyBadge.setText("SANTAP AI • " + selectedMood.toUpperCase(Locale.ROOT));
        }
    }

    private void renderInteractiveAiReply(@Nullable LlmRequestResponse.InteractiveAiResponse response) {
        hideAiThinkingState();
        if (response == null || !isAdded() || getContext() == null) {
            return;
        }
        updateAiStatusAndTasteBadges(response.fromLiveGemini);
        if (tvAiAssistantReply != null && !response.assistantReply.isEmpty()) {
            tvAiAssistantReply.setText(response.assistantReply);
            SantapMotion.animateHeroEntrance(cardAiAssistantReply, 0L);
        }
        if (btnResetAiChat != null) {
            btnResetAiChat.setVisibility(repository.getConversationTurnCount() >= 2 ? View.VISIBLE : View.GONE);
        }
        if (cgAiFollowUps != null && hsvAiFollowUps != null) {
            cgAiFollowUps.removeAllViews();
            if (response.followUpPrompts != null && !response.followUpPrompts.isEmpty()) {
                boolean isNight = (getResources().getConfiguration().uiMode
                        & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
                MoodVisualPalette.PaletteSpec palette = MoodVisualPalette.forMood(selectedMood, isNight);
                for (String followUp : response.followUpPrompts) {
                    if (followUp == null || followUp.trim().isEmpty()) continue;
                    String text = followUp.trim();
                    Chip chip = new Chip(requireContext());
                    chip.setText("↳ " + text);
                    chip.setCheckable(false);
                    chip.setTextSize(12f);
                    chip.setTextColor(palette.accentColor);
                    chip.setChipBackgroundColor(ColorStateList.valueOf(palette.accentSoftColor));
                    chip.setChipStrokeColor(ColorStateList.valueOf(palette.accentColor));
                    chip.setChipStrokeWidth(requireContext().getResources().getDisplayMetrics().density);
                    chip.setOnClickListener(v -> {
                        SantapMotion.animateSelectionPop(chip);
                        if (etAiPrompt != null) {
                            etAiPrompt.setText(text);
                            etAiPrompt.setSelection(text.length());
                        }
                        runHybridAnalysis(selectedMood, text, isNetworkAvailable());
                    });
                    cgAiFollowUps.addView(chip);
                }
                hsvAiFollowUps.setVisibility(cgAiFollowUps.getChildCount() > 0 ? View.VISIBLE : View.GONE);
            } else {
                hsvAiFollowUps.setVisibility(View.GONE);
            }
        }
    }

    private boolean isShakeSheetVisible() {
        return activeShakeSheet != null && activeShakeSheet.isShowing();
    }

    private boolean isShakeRequestActive() {
        return isShakeInFlight && (SystemClock.uptimeMillis() - shakeInFlightSinceMs) < 1500L;
    }

    private void triggerShakeAction(boolean manualTrigger) {
        if (!manualTrigger && isShakeSheetVisible()) {
            return;
        }
        if (isShakeRequestActive()) {
            return;
        }
        isShakeInFlight = true;
        shakeInFlightSinceMs = SystemClock.uptimeMillis();
        repository.triggerShakeRecommendationAsync(manualTrigger, result -> {
            Activity activity = getActivity();
            if (activity == null) {
                isShakeInFlight = false;
                return;
            }
            activity.runOnUiThread(() -> {
                isShakeInFlight = false;
                if (!isAdded() || getContext() == null || getView() == null || activity.isFinishing()) {
                    return;
                }
                if (result == null || result.scoredPlaces == null || result.scoredPlaces.isEmpty()) {
                    return;
                }
                if (!manualTrigger && isShakeSheetVisible()) {
                    return;
                }
                List<Place> updated = repository.getCulinaryPlacesSnapshot();
                updatePoiCountBadge(updated.size());
                if (adapter != null) {
                    adapter.submitPlaces(updated);
                }
                Place top = result.scoredPlaces.get(0).place;
                showShakeBottomSheet(top, manualTrigger);
            });
        });
    }

    private void showShakeBottomSheet(Place top, boolean manualTrigger) {
        Context ctx = getContext();
        if (ctx == null || !isAdded()) {
            return;
        }
        if (isShakeSheetVisible() && activeShakeSheetView != null) {
            // Saat sheet sudah terbuka, jangan dismiss+show agar tidak berkedip muncul-hilang.
            if (manualTrigger) {
                bindShakeSheetContent(ctx, activeShakeSheet, activeShakeSheetView, top);
                View cardSpotlight = activeShakeSheetView.findViewById(R.id.cardShakeSpotlight);
                if (cardSpotlight != null) {
                    SantapMotion.animateSelectionPop(cardSpotlight);
                }
            }
            return;
        }
        BottomSheetDialog sheet = new BottomSheetDialog(ctx);
        View sheetView = LayoutInflater.from(ctx).inflate(R.layout.bottom_sheet_shake_result, null);
        sheet.setContentView(sheetView);
        bindShakeSheetContent(ctx, sheet, sheetView, top);
        sheet.setOnDismissListener(dialog -> {
            if (activeShakeSheet == sheet) {
                activeShakeSheet = null;
                activeShakeSheetView = null;
            }
            shakeDetector.resetForCooldown(SystemClock.uptimeMillis(), 900L);
        });

        activeShakeSheet = sheet;
        activeShakeSheetView = sheetView;
        sheet.show();
        View cardSpotlight = sheetView.findViewById(R.id.cardShakeSpotlight);
        SantapMotion.animateHeroEntrance(cardSpotlight, 60L);
    }

    private void bindShakeSheetContent(Context ctx, BottomSheetDialog sheet, View sheetView, Place top) {
        TextView tvDelta = sheetView.findViewById(R.id.tvShakeDeltaBadge);
        ImageView ivShakePhoto = sheetView.findViewById(R.id.ivShakePhoto);
        MaterialCardView cardScore = sheetView.findViewById(R.id.cardShakeScore);
        TextView tvScore = sheetView.findViewById(R.id.tvShakeScore);
        TextView tvName = sheetView.findViewById(R.id.tvShakePlaceName);
        TextView tvMeta = sheetView.findViewById(R.id.tvShakePlaceMeta);
        TextView tvReason = sheetView.findViewById(R.id.tvShakePlaceReason);
        MaterialButton btnReroll = sheetView.findViewById(R.id.btnShakeReroll);
        MaterialButton btnShakeShare = sheetView.findViewById(R.id.btnShakeShare);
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
            triggerShakeAction(true);
        });
        if (btnShakeShare != null) {
            btnShakeShare.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                SantapMotion.animateSelectionPop(btnShakeShare);
                SharePlaceHelper.sharePlace(ctx, top, selectedMood, repository.isCurrentRaining());
            });
        }
        btnOpenDetail.setOnClickListener(v -> {
            sheet.dismiss();
            openPlaceDetail(top);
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
            LlmRequestResponse.InteractiveAiResponse latest = repository.getLatestInteractiveAiResponse();
            updateAiStatusAndTasteBadges(latest != null ? latest.fromLiveGemini : isNetworkAvailable());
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
        shakeDetector.reset();
        if (sensorManager != null && accelerometer != null) {
            sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_UI);
        }
        if (repository != null) {
            String[] replay = repository.consumePendingReplaySession();
            if (replay != null) {
                selectedMood = replay[0];
                repository.setActiveMood(selectedMood);
                syncMoodVisualTheme();
                String replayPrompt = replay[1] != null ? replay[1] : "";
                if (etAiPrompt != null) {
                    etAiPrompt.setText(replayPrompt);
                    etAiPrompt.setSelection(replayPrompt.length());
                }
                View root = getView();
                Runnable runReplay = () -> runHybridAnalysis(
                        selectedMood,
                        replayPrompt,
                        !replayPrompt.isEmpty() && isNetworkAvailable()
                );
                if (root != null) {
                    root.post(runReplay);
                } else {
                    runReplay.run();
                }
            }
        }
        if (repository != null && repository.consumePendingShakeTestInAi()) {
            shakeDetector.resetForCooldown(SystemClock.uptimeMillis(), 1000L);
            View root = getView();
            if (root != null) {
                root.post(() -> triggerShakeAction(true));
            } else {
                triggerShakeAction(true);
            }
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        isShakeInFlight = false;
        shakeDetector.reset();
        if (repository != null) {
            repository.removeWeatherListener(this);
        }
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
    }

    @Override
    public void onDestroyView() {
        isShakeInFlight = false;
        if (activeShakeSheet != null && activeShakeSheet.isShowing()) {
            activeShakeSheet.dismiss();
        }
        activeShakeSheet = null;
        activeShakeSheetView = null;
        super.onDestroyView();
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() != Sensor.TYPE_ACCELEROMETER) return;
        long now = SystemClock.uptimeMillis();
        boolean shaken = shakeDetector.onAccelerometerChanged(
                event.values[0], event.values[1], event.values[2], now);
        if (!shaken || isShakeSheetVisible() || isShakeRequestActive()) {
            return;
        }
        triggerShakeAction(false);
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        // No-op
    }
}
