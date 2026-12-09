package com.santap.app.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import androidx.appcompat.app.AppCompatDelegate;

import com.santap.app.BuildConfig;
import com.santap.app.ai.ContextFusionScorer;
import com.santap.app.ai.HybridMoodAnalyzer;
import com.santap.app.ai.LocalTrainedMoodModel;
import com.santap.app.ai.OfflineMoodLexicon;
import com.santap.app.ai.SantapAiEngine;
import com.santap.app.ai.logging.AiSessionLogger;
import com.santap.app.ai.model.MoodAnalysisInput;
import com.santap.app.ai.model.ParsedMoodIntent;
import com.santap.app.ai.model.ScoredPlace;
import com.santap.app.data.model.AiHistoryItem;
import com.santap.app.data.model.MoodSessionLog;
import com.santap.app.data.model.Place;
import com.santap.app.data.model.RecommendationLog;
import com.santap.app.data.remote.LlmApiService;
import com.santap.app.data.remote.LlmRequestResponse;
import com.santap.app.data.remote.WeatherApiService;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Local Single Source of Truth (SSOT) Repository for UI/UX, Seed Culinary POIs (36 Surabaya/ITS POIs),
 * Live Sensor Context, and Hybrid AI Engine (Gemini API + Offline Fallback).
 */
public class SantapRepository {
    public static final double DEFAULT_LAT = -7.2820; // Kawasan Kampus ITS Sukolilo, Surabaya
    public static final double DEFAULT_LON = 112.7944;
    private static final String ASSETS_SEED_FILE = "seed_places_surabaya.json";
    private static final String ASSETS_ML_MODEL_FILE = "santap_trained_model.json";
    private static final String WEATHER_CACHE_PREFS = "santap_weather_cache";
    private static final String THEME_PREFS = "santap_theme_prefs";
    private static final String KEY_NIGHT_MODE = "night_mode";
    private static final long WEATHER_REFRESH_INTERVAL_MS = 2 * 60 * 1000L;
    private static final int DEFAULT_LOCAL_USER_ID = 1;

    public interface AiAnalysisCallback {
        void onComplete(SantapAiEngine.AnalysisResult result);
    }

    public interface InteractiveAiCallback {
        void onInteractiveReply(LlmRequestResponse.InteractiveAiResponse response);
    }

    public interface WeatherContextListener {
        void onWeatherContextUpdated();
    }

    private static SantapRepository instance;
    private final List<Place> places = new ArrayList<>();
    private final List<AiHistoryItem> aiHistory = new ArrayList<>();
    private final AiSessionLogger.InMemory sessionLogger = new AiSessionLogger.InMemory();
    private final OfflineMoodLexicon offlineLexicon = new OfflineMoodLexicon();
    private final ContextFusionScorer contextScorer = new ContextFusionScorer();
    private final LlmApiService llmService;
    private final HybridMoodAnalyzer hybridAnalyzer;
    private final SantapAiEngine aiEngine;
    private final WeatherApiService weatherApiService = new WeatherApiService();
    private final ExecutorService weatherExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService interactiveAiExecutor = Executors.newSingleThreadExecutor();
    private final AtomicBoolean weatherFetchInFlight = new AtomicBoolean(false);
    private final AtomicInteger interactiveRequestSeq = new AtomicInteger(0);
    private final Set<WeatherContextListener> weatherListeners = new CopyOnWriteArraySet<>();
    private final List<String> aiConversationMemory = new ArrayList<>();
    private final Map<String, Integer> tasteCounts = new HashMap<>();
    private volatile LlmRequestResponse.InteractiveAiResponse latestInteractiveAiResponse = null;
    private volatile String pendingReplayMood = null;
    private volatile String pendingReplayPrompt = null;

    private int nextPlaceId = 100;
    private boolean assetsSeedLoaded = false;
    private boolean localMlModelLoaded = false;
    private boolean persistenceRestored = false;
    private SantapLocalPersistence localPersistence;
    private boolean weatherCacheLoaded = false;
    private volatile boolean userHasAnalyzedManually = false;
    private volatile boolean pendingShakeTestInAi = false;
    private volatile boolean manualLocationOverride = false;
    private volatile String activeMood = "Lelah";
    private Place pendingRoutePlace = null;
    private volatile long lastWeatherFetchMs = 0L;
    private int pendingNightMode = AppCompatDelegate.MODE_NIGHT_UNSPECIFIED;
    private long pendingNightModeSinceMs = 0L;
    private static final long LUX_THEME_DWELL_MS = 1200L;
    private static final long WEATHER_CACHE_MAX_AGE_MS = 3 * 60 * 60 * 1000L;
    private volatile String lastAnalysisPrompt = "";

    // Live context state (diperbarui dari MapCompassFragment / SensorDashboardFragment / Open-Meteo)
    private double currentLat = DEFAULT_LAT;
    private double currentLon = DEFAULT_LON;
    private float currentLocationAccuracyMeters = -1f;
    private long currentLocationTimestampMs = 0L;
    private boolean hasRealLocationFix = false;
    private String currentLocationSource = "Default Surabaya";
    private boolean currentGpsProviderEnabled = true;
    private float currentTempC = 29.0f;
    private int currentHumidityPercent = 70;
    private int currentWeatherCode = 2;
    private boolean currentIsRaining = false;
    private float currentAmbientLux = 30.0f;
    private boolean currentIsDay = isDayByLocalClock();
    private String currentWeatherSummary = "29°C • Cerah Berawan";
    private String currentDayNight = currentIsDay ? "Siang" : "Malam";
    private String currentWeatherSource = WeatherApiService.SOURCE_OFFLINE_DEFAULT;

    private SantapRepository() {
        this.llmService = new LlmApiService(
                BuildConfig.LLM_API_KEY,
                BuildConfig.LLM_MODEL,
                LlmApiService.DEFAULT_TIMEOUT_MS
        );
        this.hybridAnalyzer = new HybridMoodAnalyzer(llmService, offlineLexicon);
        this.aiEngine = new SantapAiEngine(hybridAnalyzer, contextScorer, sessionLogger);

        seedPlaces();
        scoreSynchronouslyOffline("lelah", "", "");
        seedHistory();
    }

    public static synchronized SantapRepository getInstance() {
        if (instance == null) {
            instance = new SantapRepository();
        }
        return instance;
    }

    /**
     * Memuat model ML hasil training Kaggle (assets/santap_trained_model.json) dan
     * 36 POI kuliner Surabaya/ITS (assets/seed_places_surabaya.json) sekali saat aplikasi dibuka.
     */
    public synchronized int ensureAssetsSeedLoaded(Context context) {
        if (context == null) {
            return 0;
        }
        if (localPersistence == null) {
            localPersistence = new SantapLocalPersistence(context);
        }
        ensureLocalMlModelLoaded(context);
        if (assetsSeedLoaded) {
            restorePersistedStateIfNeeded();
            return 0;
        }
        int added = 0;
        try (InputStream is = context.getApplicationContext().getAssets().open(ASSETS_SEED_FILE);
             BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
            JSONArray array = new JSONArray(sb.toString());
            List<Place> parsedSeeds = new ArrayList<>(array.length());
            int maxId = nextPlaceId;
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.getJSONObject(i);
                int id = obj.optInt("id", nextPlaceId++);
                if (id >= maxId) {
                    maxId = id + 1;
                }
                Place seedPlace = new Place(
                        id,
                        obj.optString("name", "Tempat Makan"),
                        formatCategoryLabel(obj.optString("category", "warung")),
                        obj.optDouble("latitude", DEFAULT_LAT),
                        obj.optDouble("longitude", DEFAULT_LON),
                        obj.optString("address", "Surabaya"),
                        obj.optInt("price_tier", 1),
                        obj.optBoolean("is_indoor", true),
                        obj.optBoolean("has_ac", false),
                        obj.optString("food_temp", "neutral"),
                        obj.optString("mood_tags", "santai"),
                        obj.optString("weather_tags", "day,night"),
                        obj.optString("light_pref", "any"),
                        obj.optString("user_vibe_tags", ""),
                        (float) obj.optDouble("base_rating", 4.5)
                );
                parsedSeeds.add(seedPlace);
            }
            nextPlaceId = Math.max(nextPlaceId, maxId + 10);

            if (!parsedSeeds.isEmpty()) {
                // Pertahankan custom/favorite places sambil menggabungkan 36 POI seed nyata
                List<Place> existingExtras = new ArrayList<>();
                for (Place p : places) {
                    if (p.isFavorite() || p.getId() >= 100) {
                        existingExtras.add(p);
                    }
                }
                places.clear();
                places.addAll(parsedSeeds);
                for (Place extra : existingExtras) {
                    if (!containsPlaceName(places, extra.getName())) {
                        places.add(0, extra);
                    }
                }
                added = parsedSeeds.size();
                assetsSeedLoaded = true;
                restorePersistedStateIfNeeded();
                // Langsung beri skor awal sesuai konteks saat ini agar tampilan awal rapi
                scoreSynchronouslyOffline("lelah", "", "");
            }
        } catch (Exception ignored) {
            restorePersistedStateIfNeeded();
            // Tetap aman menggunakan 8 fallback seed jika asset gagal dibaca
        }
        return added;
    }

    private synchronized void restorePersistedStateIfNeeded() {
        if (persistenceRestored || localPersistence == null) {
            return;
        }
        persistenceRestored = true;

        // 1. Pulihkan pin peta kustom pengguna
        List<Place> savedCustom = localPersistence.loadCustomPlaces();
        for (Place custom : savedCustom) {
            if (!containsPlaceName(places, custom.getName())) {
                custom.setDistanceMeters(haversineMeters(currentLat, currentLon, custom.getLatitude(), custom.getLongitude()));
                places.add(0, custom);
                if (custom.getId() >= nextPlaceId) {
                    nextPlaceId = custom.getId() + 1;
                }
            }
        }

        // 2. Pulihkan favorit & tag suasana pengguna
        Set<Integer> favIds = localPersistence.loadFavoriteIds();
        Map<Integer, List<String>> savedTags = localPersistence.loadVibeTagsMap();
        for (Place p : places) {
            if (favIds.contains(p.getId())) {
                p.setFavorite(true);
            }
            List<String> customTags = savedTags.get(p.getId());
            if (customTags != null) {
                p.getVibeTags().clear();
                p.getVibeTags().addAll(customTags);
                p.userVibeTags = joinTagsCsv(customTags);
            }
        }

        // 3. Pulihkan riwayat AI
        if (localPersistence.hasPersistedHistory()) {
            List<AiHistoryItem> persistedHistory = localPersistence.loadAiHistory();
            aiHistory.clear();
            aiHistory.addAll(persistedHistory);
        }

        // 4. Pulihkan profil selera pribadi
        Map<String, Integer> loadedTaste = localPersistence.loadTasteCounts();
        if (loadedTaste != null && !loadedTaste.isEmpty()) {
            tasteCounts.clear();
            tasteCounts.putAll(loadedTaste);
        }
    }

    private static String joinTagsCsv(List<String> tags) {
        if (tags == null || tags.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (String tag : tags) {
            if (tag == null || tag.trim().isEmpty()) continue;
            if (sb.length() > 0) sb.append(",");
            sb.append(tag.trim());
        }
        return sb.toString();
    }

    /**
     * Alias kompatibel yang mendelegasikan ke refreshWeatherAsync (WeatherApiService)
     * agar hanya ada 1 sumber Open-Meteo tunggal dan label sumber/cache konsisten (BUG-SANTAP-013).
     */
    public void fetchLiveWeatherAsync(boolean forceRefresh, Runnable onUpdated) {
        if (onUpdated != null) {
            WeatherContextListener oneShot = new WeatherContextListener() {
                @Override
                public void onWeatherContextUpdated() {
                    removeWeatherListener(this);
                    onUpdated.run();
                }
            };
            addWeatherListener(oneShot);
        }
        refreshWeatherAsync(null, forceRefresh);
    }

    public int getCurrentHumidity() {
        return currentHumidityPercent;
    }

    public synchronized boolean ensureLocalMlModelLoaded(Context context) {
        if (localMlModelLoaded || context == null) {
            return localMlModelLoaded;
        }
        try (InputStream is = context.getApplicationContext().getAssets().open(ASSETS_ML_MODEL_FILE)) {
            LocalTrainedMoodModel trainedModel = LocalTrainedMoodModel.loadFromStream(is);
            hybridAnalyzer.setLocalTrainedModel(trainedModel);
            localMlModelLoaded = true;
        } catch (Exception ignored) {
            // Aman fallback ke Gemini API / OfflineMoodLexicon bila asset tidak tersedia
        }
        return localMlModelLoaded;
    }

    public boolean isLocalMlModelLoaded() {
        return localMlModelLoaded;
    }

    public boolean isLiveGeminiConfigured() {
        return llmService != null && llmService.isConfigured();
    }

    public LlmRequestResponse.InteractiveAiResponse getLatestInteractiveAiResponse() {
        return latestInteractiveAiResponse;
    }

    public synchronized int getConversationTurnCount() {
        return aiConversationMemory.size();
    }

    public synchronized void resetAiConversationMemory() {
        aiConversationMemory.clear();
        latestInteractiveAiResponse = null;
        interactiveRequestSeq.incrementAndGet();
    }

    /**
     * Tahap 2 Hybrid AI (Retrieval + Gemini Generation):
     * Mengirim konteks mood/curhat + cuaca + Top-6 tempat makan terbaik beserta memori obrolan singkat
     * ke Gemini API agar Gemini sendiri yang mengarang balasan interaktif, alasan unik tiap tempat,
     * dan 3 opsi lanjutan obrolan secara real-time. Otomatis fallback bersih saat offline.
     */
    public void generateInteractiveAiReplyAsync(
            String selectedMood,
            String promptText,
            String initialFoodPref,
            SantapAiEngine.AnalysisResult baseResult,
            boolean isOnline,
            InteractiveAiCallback callback
    ) {
        if (baseResult == null || baseResult.scoredPlaces == null || baseResult.scoredPlaces.isEmpty()) {
            return;
        }
        final int requestId = interactiveRequestSeq.incrementAndGet();
        final MoodAnalysisInput input = buildContextInput(selectedMood, promptText, initialFoodPref);
        final List<ScoredPlace> topSnapshot = new ArrayList<>(
                baseResult.scoredPlaces.subList(0, Math.min(6, baseResult.scoredPlaces.size())));
        final List<String> historySnapshot;
        synchronized (this) {
            historySnapshot = new ArrayList<>(aiConversationMemory);
        }

        interactiveAiExecutor.execute(() -> {
            if (requestId != interactiveRequestSeq.get()) {
                return;
            }
            LlmRequestResponse.InteractiveAiResponse response = null;
            if (isOnline && llmService != null && llmService.isConfigured()) {
                try {
                    response = llmService.generateInteractiveRecommendation(
                            input,
                            baseResult.intent,
                            topSnapshot,
                            historySnapshot,
                            getPersonalTasteSummary()
                    );
                } catch (Exception ignoredFallback) {
                    // Fallback bersih di bawah tanpa crash saat jaringan lambat / offline
                }
            }

            if (requestId != interactiveRequestSeq.get()) {
                return;
            }

            if (response == null || response.assistantReply.isEmpty()) {
                response = buildOfflineInteractiveFallback(selectedMood, promptText, baseResult, topSnapshot);
            } else {
                applyInteractiveReasonsToPlaces(response.placeReasonsById);
                recordConversationTurn(selectedMood, promptText, response.assistantReply);
            }

            latestInteractiveAiResponse = response;
            if (callback != null) {
                callback.onInteractiveReply(response);
            }
        });
    }

    private synchronized void applyInteractiveReasonsToPlaces(Map<Integer, String> placeReasonsById) {
        if (placeReasonsById == null || placeReasonsById.isEmpty()) {
            return;
        }
        for (Place place : places) {
            String geminiReason = placeReasonsById.get(place.getId());
            if (geminiReason != null && !geminiReason.trim().isEmpty()) {
                place.setAiReason(geminiReason.trim());
            }
        }
    }

    private synchronized void recordConversationTurn(String selectedMood, String promptText, String assistantReply) {
        String userSummary = (promptText != null && !promptText.trim().isEmpty())
                ? promptText.trim()
                : ("Pilih mood " + (selectedMood != null ? selectedMood : activeMood));
        aiConversationMemory.add("User: " + userSummary);
        if (assistantReply != null && !assistantReply.trim().isEmpty()) {
            aiConversationMemory.add("SANTAP AI: " + assistantReply.trim());
        }
        while (aiConversationMemory.size() > 6) {
            aiConversationMemory.remove(0);
        }
    }

    private LlmRequestResponse.InteractiveAiResponse buildOfflineInteractiveFallback(
            String selectedMood,
            String promptText,
            SantapAiEngine.AnalysisResult baseResult,
            List<ScoredPlace> topSnapshot
    ) {
        String mood = (selectedMood != null && !selectedMood.trim().isEmpty())
                ? selectedMood.trim()
                : (baseResult.intent != null ? capitalize(baseResult.intent.detectedEmotion) : activeMood);
        String topName = (!topSnapshot.isEmpty() && topSnapshot.get(0).place != null)
                ? topSnapshot.get(0).place.getName()
                : "pilihan terdekat";
        String weatherDesc = currentIsRaining
                ? "cuaca sedang hujan (" + Math.round(currentTempC) + "°C)"
                : "suhu " + Math.round(currentTempC) + "°C";
        String reply;
        if (promptText != null && !promptText.trim().isEmpty()) {
            reply = String.format(
                    Locale.ROOT,
                    "Siap, aku sudah sesuaikan untuk \"%s\" saat %s. Rekomendasi utamaku sekarang %s, mau disaring lagi?",
                    promptText.trim(),
                    weatherDesc,
                    topName
            );
        } else {
            reply = String.format(
                    Locale.ROOT,
                    "Untuk mood %s saat %s, %s paling pas di sekitarmu sekarang. Ceritakan saja kalau ingin cari rasa atau suasana lain!",
                    mood,
                    weatherDesc,
                    topName
            );
        }
        List<String> followUps = new ArrayList<>();
        followUps.add("Cari yang lebih hemat");
        followUps.add(currentIsRaining ? "Pengen kuah hangat" : "Cari yang dingin ber-AC");
        followUps.add("Yang pedas mengenyangkan");
        return new LlmRequestResponse.InteractiveAiResponse(reply, Collections.emptyMap(), followUps, false);
    }

    public void setAiRoutingMode(HybridMoodAnalyzer.RoutingMode mode) {
        hybridAnalyzer.setRoutingMode(mode);
    }

    public HybridMoodAnalyzer.RoutingMode getAiRoutingMode() {
        return hybridAnalyzer.getRoutingMode();
    }

    private static boolean containsPlaceName(List<Place> list, String name) {
        for (Place p : list) {
            if (p.getName() != null && p.getName().equalsIgnoreCase(name)) {
                return true;
            }
        }
        return false;
    }

    private static String formatCategoryLabel(String rawCategory) {
        if (rawCategory == null) return "Warung";
        switch (rawCategory.toLowerCase(Locale.ROOT).trim()) {
            case "bakmi_kuah": return "Bakmi Kuah";
            case "kedai_minum": return "Kedai Minum";
            case "kafe": return "Kafe";
            case "resto": return "Resto";
            default: return "Warung";
        }
    }

    private void seedPlaces() {
        places.add(new Place(1, "Bakmi & Soto Hangat Cak Har", "Bakmi Kuah", -7.2841, 112.7921,
                "Jl. Arif Rahman Hakim No. 45, Keputih", 1, true, false, "hot_soup",
                "stres,lelah,hemat,lapar", "rain,cool,night", 92,
                "Cocok saat cuaca dingin/hujan & butuh makanan berkuah hangat ramah kantong."));
        places.add(new Place(2, "Kopi & Ruang Nugas Keputih", "Kafe", -7.2802, 112.7965,
                "Jl. Keputih Tegal Timur No. 18", 2, true, true, "warm",
                "stres,senang,santai,nugas", "rain,hot,day,night", 86,
                "Ruangan indoor ber-AC dengan pencahayaan nyaman untuk melepas penat."));
        places.add(new Place(3, "Warung Penyetan Mbak Yanti", "Warung", -7.2865, 112.7932,
                "Jl. Kejawan Putih Tambak No. 12", 1, true, false, "warm",
                "lapar,hemat,stres", "day,night,cool", 79,
                "Porsi mengenyangkan dan harga mahasiswa untuk mengatasi lapar berat."));
        places.add(new Place(4, "Es Teler & Gelato Segar Mulyosari", "Kedai Minum", -7.2755, 112.7918,
                "Jl. Raya Mulyosari No. 102", 2, true, true, "cold_fresh",
                "senang,stres", "hot,day", 68,
                "Minuman dingin menyegarkan dengan ruangan ber-AC, ideal saat siang terik."));
        places.add(new Place(5, "Mie Gacoan & Dimsum Sukolilo", "Resto", -7.2882, 112.7895,
                "Jl. Dr. Ir. H. Soekarno No. 77", 1, true, true, "warm",
                "senang,hemat,lapar", "day,night", 74,
                "Pilihan pedas populer dengan harga terjangkau dan area luas."));
        places.add(new Place(6, "Rawon & Empal Malam Gubeng", "Warung", -7.2788, 112.7850,
                "Jl. Kertajaya Indah Timur No. 29", 2, true, false, "hot_soup",
                "lelah,lapar", "rain,night,cool", 83,
                "Kuah hangat kaya rempah cocok untuk memulihkan energi di malam hari."));
        places.add(new Place(7, "Bistro Teras Kampus", "Resto", -7.2830, 112.7978,
                "Jl. Teknik Kimia No. 8, ITS", 3, true, true, "neutral",
                "senang,santai", "day,night,hot", 46,
                "Suasana tenang kelas premium untuk perayaan atau makan bersama."));
        places.add(new Place(8, "Wedang Ronde & Angkringan Pak Budi", "Kedai Minum", -7.2852, 112.7982,
                "Jl. Keputih Permai Blok A", 1, false, false, "hot_soup",
                "stres,lelah,hemat", "cool,night", 81,
                "Hangat, tenang, dan sangat hemat untuk bersantai di malam hari."));
        recalculateDistances();
    }

    private void seedHistory() {
        aiHistory.add(new AiHistoryItem("Hari ini, 19:40", "Lelah • \"pengen yang berkuah hangat & murah\"",
                "26°C • Hujan Ringan • Malam", "Bakso Pak Djo Keputih", 92));
        aiHistory.add(new AiHistoryItem("Kemarin, 12:15", "Stres • \"butuh tempat adem buat nugas\"",
                "33°C • Cerah Terik • Siang", "Tropikal Coffee Keputih", 88));
    }

    /**
     * Menjalankan analisis Hybrid AI (Gemini API + Offline Lexicon Fallback) secara asynchronous
     * menggunakan SantapAiEngine, memperbarui skor/alasan seluruh tempat makan (Fitur 1 & 2),
     * dan otomatis mencatat riwayat sesi ke Fitur 4.
     */
    public void analyzeMoodAsync(
            String selectedMood,
            String promptText,
            String initialFoodPref,
            boolean isOnline,
            AiAnalysisCallback callback
    ) {
        userHasAnalyzedManually = true;
        this.lastAnalysisPrompt = promptText != null ? promptText.trim() : "";
        boolean hasPromptText = !this.lastAnalysisPrompt.isEmpty();
        if (!hasPromptText && selectedMood != null && !selectedMood.trim().isEmpty()) {
            activeMood = selectedMood.trim();
        }
        MoodAnalysisInput input = buildContextInput(selectedMood, promptText, initialFoodPref);
        List<Place> snapshot = getCulinaryPlacesSnapshot();

        aiEngine.analyzeAndRankAsync(DEFAULT_LOCAL_USER_ID, input, snapshot, isOnline, result -> {
            if (result != null && result.intent != null && result.intent.detectedEmotion != null
                    && !result.intent.detectedEmotion.trim().isEmpty()
                    && (hasPromptText || selectedMood == null || selectedMood.trim().isEmpty())) {
                activeMood = capitalize(result.intent.detectedEmotion.trim());
            } else if (selectedMood != null && !selectedMood.trim().isEmpty()) {
                activeMood = selectedMood.trim();
            }
            applyScoredResultsToRepository(result.scoredPlaces);
            appendHistoryFromResult(selectedMood, promptText, result);
            if (callback != null) {
                callback.onComplete(result);
            }
        });
    }

    /**
     * Menangani aksi Kocok HP (Shake-to-SANTAP) menggunakan SantapAiEngine:
     * menerapkan debounce 1000 ms, Weighted Shuffle pada Top-6, memperbarui urutan places,
     * dan mencatat log dengan triggered_by_shake = true.
     */
    public void triggerShakeRecommendationAsync(AiAnalysisCallback callback) {
        triggerShakeRecommendationAsync(false, callback);
    }

    public void triggerShakeRecommendationAsync(boolean bypassDebounce, AiAnalysisCallback callback) {
        // Pastikan baseline sudah tersedia sebelum shake pertama kali
        if (places.isEmpty()) {
            return;
        }
        userHasAnalyzedManually = true;
        aiEngine.onShakeDetected(DEFAULT_LOCAL_USER_ID, bypassDebounce, result -> {
            if (result != null && result.scoredPlaces != null && !result.scoredPlaces.isEmpty()) {
                applyScoredResultsToRepository(result.scoredPlaces);
                appendHistoryFromResult("Shake", "Acak ulang rekomendasi AI", result);
            }
            if (callback != null) {
                callback.onComplete(result);
            }
        });
    }

    /**
     * Mereset filter & mengembalikan urutan rekomendasi ke urutan skor deterministik terbaik.
     */
    public synchronized List<Place> resetAiOrderAndFilters() {
        List<ScoredPlace> restored = aiEngine.resetFilterAndRestoreOrder();
        if (restored != null && !restored.isEmpty()) {
            applyScoredResultsToRepository(restored);
        } else {
            Collections.sort(places, (a, b) -> Integer.compare(b.getAiScore(), a.getAiScore()));
        }
        return places;
    }

    private MoodAnalysisInput buildContextInput(String selectedMood, String promptText, String initialFoodPref) {
        MoodAnalysisInput input = new MoodAnalysisInput();
        input.selectedEmoji = selectedMood != null ? selectedMood.trim() : "";
        input.rawText = promptText != null ? promptText.trim() : "";
        input.initialFoodPref = initialFoodPref != null ? initialFoodPref : "";
        input.userLat = currentLat;
        input.userLon = currentLon;
        input.weatherTempC = currentTempC;
        input.weatherCode = currentWeatherCode;
        input.isRaining = currentIsRaining;
        input.ambientLux = currentAmbientLux;
        input.isDay = currentIsDay;
        input.maxRadiusMeters = MoodAnalysisInput.DEFAULT_MAX_RADIUS_METERS;
        return input;
    }

    private synchronized void applyScoredResultsToRepository(List<ScoredPlace> scoredPlaces) {
        if (scoredPlaces == null || scoredPlaces.isEmpty()) {
            return;
        }
        int totalSignals = tasteCounts.getOrDefault("total_signals", 0);
        Map<Integer, ScoredPlace> byId = new HashMap<>();
        List<Place> reordered = new ArrayList<>(scoredPlaces.size());
        for (ScoredPlace sp : scoredPlaces) {
            int baseScore = Math.round(sp.totalScore);
            int boost = totalSignals > 0 ? computePersonalTasteBoost(sp.place) : 0;
            sp.place.setAiScore(Math.min(100, baseScore + boost));
            sp.place.setAiMoodScore(Math.round(sp.moodScore));
            sp.place.setAiWeatherScore(Math.round(sp.weatherScore));
            sp.place.setAiDistanceScore(Math.round(sp.distanceScore));
            sp.place.setAiReason(sp.aiReason);
            sp.place.setDistanceMeters(sp.distanceMeters);
            byId.put(sp.place.getId(), sp);
            reordered.add(sp.place);
        }
        // Pertahankan place lain yang mungkin baru ditambahkan secara concurrent
        for (Place existing : places) {
            if (!byId.containsKey(existing.getId())) {
                reordered.add(existing);
            }
        }
        if (totalSignals > 0) {
            Collections.sort(reordered, (a, b) -> Integer.compare(b.getAiScore(), a.getAiScore()));
        }
        places.clear();
        places.addAll(reordered);
    }

    private int computePersonalTasteBoost(Place place) {
        if (place == null) return 0;
        int boost = 0;
        String foodTemp = place.foodTemp != null ? place.foodTemp : "";
        if ("hot_soup".equals(foodTemp) && tasteCounts.getOrDefault("hot_soup", 0) > 0) {
            boost += 2;
        } else if ("cold_fresh".equals(foodTemp) && tasteCounts.getOrDefault("cold_fresh", 0) > 0) {
            boost += 2;
        } else if ("warm".equals(foodTemp) && tasteCounts.getOrDefault("warm", 0) > 0) {
            boost += 1;
        }
        if (place.isHasAc() && tasteCounts.getOrDefault("has_ac", 0) > 0) {
            boost += 1;
        }
        if (place.getPriceTier() == 1 && tasteCounts.getOrDefault("budget", 0) > 0) {
            boost += 1;
        }
        return Math.min(4, boost);
    }

    public synchronized void recordPositiveTasteSignal(Place place) {
        if (place == null) return;
        String temp = place.foodTemp != null ? place.foodTemp : "";
        if ("hot_soup".equals(temp) || "warm".equals(temp) || "cold_fresh".equals(temp)) {
            tasteCounts.put(temp, tasteCounts.getOrDefault(temp, 0) + 1);
        }
        if (place.isHasAc()) {
            tasteCounts.put("has_ac", tasteCounts.getOrDefault("has_ac", 0) + 1);
        }
        if (place.getPriceTier() == 1) {
            tasteCounts.put("budget", tasteCounts.getOrDefault("budget", 0) + 1);
        }
        String lowerName = place.getName() != null ? place.getName().toLowerCase(Locale.ROOT) : "";
        String lowerCat = place.getCategory() != null ? place.getCategory().toLowerCase(Locale.ROOT) : "";
        if (lowerCat.contains("kafe") || lowerName.contains("kopi") || lowerName.contains("cafe")) {
            tasteCounts.put("kafe", tasteCounts.getOrDefault("kafe", 0) + 1);
        }
        if (lowerName.contains("penyet") || lowerName.contains("sambel") || lowerName.contains("sambal")
                || lowerName.contains("geprek") || lowerName.contains("gacoan") || lowerName.contains("rawon")) {
            tasteCounts.put("pedas", tasteCounts.getOrDefault("pedas", 0) + 1);
        }
        tasteCounts.put("total_signals", tasteCounts.getOrDefault("total_signals", 0) + 1);
        if (localPersistence != null) {
            localPersistence.saveTasteCounts(tasteCounts);
        }
    }

    public synchronized int getPersonalTasteSignalCount() {
        return tasteCounts.getOrDefault("total_signals", 0);
    }

    public synchronized String getPersonalTasteSummary() {
        int total = tasteCounts.getOrDefault("total_signals", 0);
        if (total <= 0) {
            return "";
        }
        List<Map.Entry<String, Integer>> ranked = new ArrayList<>();
        String[] trackedKeys = {"hot_soup", "has_ac", "budget", "cold_fresh", "pedas", "kafe", "warm"};
        for (String key : trackedKeys) {
            int count = tasteCounts.getOrDefault(key, 0);
            if (count > 0) {
                ranked.add(new java.util.AbstractMap.SimpleEntry<>(key, count));
            }
        }
        if (ranked.isEmpty()) {
            return "";
        }
        ranked.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        StringBuilder sb = new StringBuilder();
        int limit = Math.min(2, ranked.size());
        for (int i = 0; i < limit; i++) {
            if (i > 0) sb.append(" • ");
            sb.append(formatTasteKeyLabel(ranked.get(i).getKey()));
        }
        sb.append(" (").append(total).append("x)");
        return sb.toString();
    }

    private static String formatTasteKeyLabel(String key) {
        switch (key) {
            case "hot_soup": return "Kuah Hangat";
            case "has_ac": return "Ber-AC";
            case "budget": return "Hemat";
            case "cold_fresh": return "Segar Dingin";
            case "pedas": return "Selera Pedas";
            case "kafe": return "Suasana Kafe";
            case "warm": return "Hidangan Hangat";
            default: return "Kuliner Favorit";
        }
    }

    public synchronized void setPendingReplaySession(String mood, String prompt) {
        this.pendingReplayMood = mood;
        this.pendingReplayPrompt = prompt;
    }

    public synchronized String[] consumePendingReplaySession() {
        if (pendingReplayMood == null && pendingReplayPrompt == null) {
            return null;
        }
        String[] result = new String[]{
                pendingReplayMood != null ? pendingReplayMood : activeMood,
                pendingReplayPrompt != null ? pendingReplayPrompt : ""
        };
        pendingReplayMood = null;
        pendingReplayPrompt = null;
        return result;
    }

    private void appendHistoryFromResult(
            String selectedMood,
            String promptText,
            SantapAiEngine.AnalysisResult result
    ) {
        if (result == null || result.scoredPlaces == null || result.scoredPlaces.isEmpty()) {
            return;
        }
        ScoredPlace top = result.scoredPlaces.get(0);
        String timeStr = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
        String moodTitle = result.triggeredByShake
                ? "Acak Menu"
                : ((selectedMood != null && !selectedMood.trim().isEmpty())
                ? selectedMood.trim()
                : (result.intent != null ? capitalize(result.intent.detectedEmotion) : "Santai"));
        String inputLabel = (promptText == null || promptText.trim().isEmpty())
                ? moodTitle
                : moodTitle + " • \"" + promptText.trim() + "\"";

        addAiHistory(new AiHistoryItem(
                "Hari ini, " + timeStr,
                inputLabel,
                currentWeatherSummary + " • " + currentDayNight,
                top.place.getName(),
                Math.round(top.totalScore)
        ));
    }

    private static String capitalize(String text) {
        if (text == null || text.isEmpty()) return "Santai";
        return text.substring(0, 1).toUpperCase(Locale.ROOT) + text.substring(1);
    }

    public Place getPendingRoutePlace() { return pendingRoutePlace; }
    public void setPendingRoutePlace(Place place) { this.pendingRoutePlace = place; }

    public String getActiveMood() {
        return activeMood != null ? activeMood : "Lelah";
    }

    public void setActiveMood(String mood) {
        if (mood != null && !mood.trim().isEmpty()) {
            this.activeMood = mood.trim();
        }
    }

    public synchronized int mergeOverpassPlaces(List<Place> fetched) {
        if (fetched == null || fetched.isEmpty()) return 0;
        int added = 0;
        for (Place incoming : fetched) {
            if (!containsPlaceName(places, incoming.getName())) {
                incoming.setDistanceMeters(haversineMeters(currentLat, currentLon,
                        incoming.getLatitude(), incoming.getLongitude()));
                places.add(incoming);
                added++;
            }
        }
        return added;
    }

    public List<Place> getPlaces() {
        return places;
    }

    /**
     * Snapshot thread-safe untuk Adapter/UI agar terbebas dari mutasi lintas-thread (BUG-SANTAP-005).
     */
    public synchronized List<Place> getPlacesSnapshot() {
        return new ArrayList<>(places);
    }

    /**
     * Snapshot khusus tempat kuliner (mengecualikan POI non-kuliner seperti Masjid/Ibadah dari Overpass, BUG-SANTAP-011).
     */
    public synchronized List<Place> getCulinaryPlacesSnapshot() {
        List<Place> culinary = new ArrayList<>(places.size());
        for (Place p : places) {
            if (p != null && !isNonCulinaryPlace(p)) {
                culinary.add(p);
            }
        }
        return culinary;
    }

    public static boolean isNonCulinaryPlace(Place place) {
        if (place == null || place.getCategory() == null) return false;
        String cat = place.getCategory().toLowerCase(Locale.ROOT);
        return cat.contains("masjid") || cat.contains("ibadah") || cat.contains("place_of_worship");
    }

    public synchronized void setPlaceFavorite(Place place, boolean favorite) {
        if (place == null) return;
        place.setFavorite(favorite);
        if (favorite) {
            recordPositiveTasteSignal(place);
        }
        if (localPersistence != null) {
            localPersistence.saveFavorites(places);
            if (place.getId() >= 100 && place.getId() < 1000) {
                localPersistence.saveCustomPlaces(places);
            }
        }
    }

    public synchronized void updatePlaceVibeTags(Place place, List<String> newTags) {
        if (place == null) return;
        place.getVibeTags().clear();
        if (newTags != null) {
            place.getVibeTags().addAll(newTags);
        }
        place.userVibeTags = joinTagsCsv(place.getVibeTags());
        if (localPersistence != null) {
            localPersistence.saveVibeTags(places);
        }
    }

    public synchronized Place addCustomPlace(String name, String category, double lat, double lon,
                                             String address, boolean favorite) {
        String safeAddress = (address == null || address.trim().isEmpty())
                ? String.format(Locale.US, "Titik Peta (%.4f, %.4f)", lat, lon)
                : address.trim();
        Place custom = new Place(
                nextPlaceId++,
                name.trim(),
                category,
                lat,
                lon,
                safeAddress,
                1,
                true,
                false,
                "neutral",
                "santai,hemat,senang",
                "day,night,rain,hot",
                85,
                "Lokasi ditandai manual dari peta (" + category + ")."
        );
        custom.setFavorite(favorite);
        custom.setDistanceMeters(haversineMeters(currentLat, currentLon, lat, lon));
        places.add(0, custom);
        if (localPersistence != null) {
            localPersistence.saveCustomPlaces(places);
            if (favorite) {
                localPersistence.saveFavorites(places);
            }
        }
        return custom;
    }

    public synchronized Place getPlaceById(int id) {
        for (Place p : places) {
            if (p.getId() == id) return p;
        }
        return null;
    }

    public synchronized List<Place> getFavoritePlaces() {
        List<Place> favs = new ArrayList<>();
        for (Place p : places) {
            if (p.isFavorite()) favs.add(p);
        }
        return favs;
    }

    public synchronized List<AiHistoryItem> getAiHistory() {
        return new ArrayList<>(aiHistory);
    }

    public synchronized void addAiHistory(AiHistoryItem item) {
        aiHistory.add(0, item);
        if (aiHistory.size() > 50) {
            aiHistory.subList(50, aiHistory.size()).clear();
        }
        if (localPersistence != null) {
            localPersistence.saveAiHistory(aiHistory);
        }
    }

    public List<MoodSessionLog> getMoodSessionLogs() {
        return sessionLogger.getSessions();
    }

    public List<RecommendationLog> getRecommendationLogs() {
        return sessionLogger.getRecommendations();
    }

    public void updateLocation(double lat, double lon) {
        updateLocation(lat, lon, -1f, "Lokasi Diperbarui");
    }

    public void updateLocation(double lat, double lon, float accuracyMeters, String sourceLabel) {
        updateLocation(lat, lon, accuracyMeters, System.currentTimeMillis(), sourceLabel);
    }

    public synchronized void updateLocation(double lat, double lon, float accuracyMeters, long fixTimeMs, String sourceLabel) {
        this.currentLat = lat;
        this.currentLon = lon;
        this.currentLocationAccuracyMeters = accuracyMeters;
        this.currentLocationTimestampMs = fixTimeMs > 0L ? fixTimeMs : System.currentTimeMillis();
        if (sourceLabel != null && !sourceLabel.trim().isEmpty()) {
            this.currentLocationSource = sourceLabel.trim();
        }
        this.manualLocationOverride = "Mode Kampus ITS".equals(this.currentLocationSource)
                || "Lokasi Saya (Manual)".equals(this.currentLocationSource);
        this.hasRealLocationFix = this.manualLocationOverride
                || accuracyMeters >= 0f
                || "Fused GPS".equals(this.currentLocationSource)
                || "GPS Real-Time".equals(this.currentLocationSource)
                || "Lokasi Terakhir".equals(this.currentLocationSource);
        this.currentGpsProviderEnabled = true;
        recalculateDistancesKeepingOrder();
        notifyWeatherListeners();
    }

    /**
     * Memperbarui koordinat GPS hanya jika kandidat lokasi valid, akurat, dan tidak menyebabkan
     * lompatan kasar dari network/cell-tower atau jitter mikro saat diam.
     */
    public synchronized boolean updateGpsFixIfBetter(double lat, double lon, float accuracyMeters,
                                                     long fixTimeMs, String sourceLabel) {
        if (manualLocationOverride) {
            return false;
        }
        long candidateTime = fixTimeMs > 0L ? fixTimeMs : System.currentTimeMillis();
        if (!isAcceptableLocationCandidate(
                lat, lon, accuracyMeters, candidateTime,
                currentLat, currentLon, currentLocationAccuracyMeters, currentLocationTimestampMs,
                hasRealLocationFix)) {
            return false;
        }
        updateLocation(lat, lon, accuracyMeters, candidateTime, sourceLabel);
        return true;
    }

    public static boolean isAcceptableLocationCandidate(
            double candidateLat, double candidateLon, float candidateAccuracyM, long candidateTimeMs,
            double activeLat, double activeLon, float activeAccuracyM, long activeTimeMs, boolean hasRealFix) {
        if (Double.isNaN(candidateLat) || Double.isNaN(candidateLon)
                || (candidateLat == 0.0 && candidateLon == 0.0)
                || Math.abs(candidateLat) > 90.0 || Math.abs(candidateLon) > 180.0) {
            return false;
        }
        // Abaikan koordinat default emulator Google US (Mountain View)
        if (candidateLat > 15.0 && candidateLon < -50.0) {
            return false;
        }
        // Tolak fix sangat kasar (> 200 m) jika akurasi tersedia
        if (candidateAccuracyM > 200f && hasRealFix) {
            return false;
        }
        if (!hasRealFix) {
            return candidateAccuracyM < 0f || candidateAccuracyM <= 500f;
        }

        long timeDeltaMs = candidateTimeMs - activeTimeMs;
        // Abaikan cached fix yang jauh lebih lama (> 60 detik lebih tua) dari fix aktif
        if (timeDeltaMs < -60_000L) {
            return false;
        }

        double distMeters = haversineMeters(activeLat, activeLon, candidateLat, candidateLon);
        if (candidateAccuracyM > 0f && activeAccuracyM > 0f) {
            // Abaikan jitter kecil saat perangkat diam kecuali akurasi membaik signifikan
            double jitterRadiusM = Math.max(12.0, activeAccuracyM * 0.5);
            if (distMeters < jitterRadiusM && candidateAccuracyM >= activeAccuracyM - 2f) {
                return false;
            }
            // Terima jika akurasi jauh lebih baik dan relatif baru
            if (candidateAccuracyM <= activeAccuracyM * 0.7f && timeDeltaMs >= -30_000L) {
                return true;
            }
            // Tolak lompatan ke lokasi baru dari sinyal jauh lebih kasar (cell tower / IP)
            if (candidateAccuracyM > Math.max(activeAccuracyM * 2.0f, activeAccuracyM + 40f)
                    && timeDeltaMs < 180_000L) {
                return false;
            }
        } else if (candidateAccuracyM < 0f && activeAccuracyM > 0f) {
            // Jangan pernah menimpa fix GPS berakurasi terukur dengan sumber tanpa akurasi
            return false;
        }

        return distMeters >= 12.0 || (candidateAccuracyM > 0f && activeAccuracyM < 0f);
    }

    public boolean hasRealGpsFix() {
        return hasRealLocationFix;
    }

    public boolean isManualLocationOverride() {
        return manualLocationOverride;
    }

    public void setManualLocationOverride(boolean manualLocationOverride) {
        this.manualLocationOverride = manualLocationOverride;
    }

    public void requestPendingShakeTestInAi() {
        this.pendingShakeTestInAi = true;
    }

    public synchronized boolean consumePendingShakeTestInAi() {
        boolean pending = this.pendingShakeTestInAi;
        this.pendingShakeTestInAi = false;
        return pending;
    }

    public void updateGpsAvailability(boolean providerEnabled, String sourceLabel) {
        this.currentGpsProviderEnabled = providerEnabled;
        if (sourceLabel != null && !sourceLabel.trim().isEmpty()) {
            this.currentLocationSource = sourceLabel.trim();
        }
        notifyWeatherListeners();
    }

    public float getCurrentLocationAccuracyMeters() { return currentLocationAccuracyMeters; }
    public String getCurrentLocationSource() { return currentLocationSource; }
    public boolean isCurrentGpsProviderEnabled() { return currentGpsProviderEnabled; }

    public static String formatGpsStatusLabel(boolean hasPermission, boolean providerEnabled,
                                              float accuracyMeters, String sourceLabel) {
        if (!hasPermission) {
            return "● Izin Lokasi Belum Aktif";
        }
        if (!providerEnabled) {
            return "● GPS Nonaktif (Default)";
        }
        if (accuracyMeters >= 0f) {
            return String.format(Locale.getDefault(), "● Aktif • Akurasi ±%d m", Math.round(accuracyMeters));
        }
        String src = (sourceLabel != null && !sourceLabel.trim().isEmpty()) ? sourceLabel : "Siap";
        return "● Aktif (" + src + ")";
    }

    public void addWeatherListener(WeatherContextListener listener) {
        if (listener != null) {
            weatherListeners.add(listener);
        }
    }

    public void removeWeatherListener(WeatherContextListener listener) {
        if (listener != null) {
            weatherListeners.remove(listener);
        }
    }

    /**
     * Memuat cache cuaca terakhir Open-Meteo dari SharedPreferences (mitigasi offline SSOT R-01).
     */
    public synchronized void ensureWeatherCacheLoaded(Context context) {
        if (weatherCacheLoaded || context == null) {
            return;
        }
        weatherCacheLoaded = true;
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(WEATHER_CACHE_PREFS, Context.MODE_PRIVATE);
        if (!prefs.contains("summary") || !prefs.getBoolean("cache_v2", false)) {
            return;
        }
        long fetchedAtMs = prefs.getLong("fetched_at_ms", 0L);
        if (fetchedAtMs <= 0L || (System.currentTimeMillis() - fetchedAtMs) > WEATHER_CACHE_MAX_AGE_MS) {
            return;
        }
        float tempC = prefs.getFloat("temp_c", currentTempC);
        int humidity = prefs.getInt("humidity_percent", currentHumidityPercent);
        int code = prefs.getInt("weather_code", currentWeatherCode);
        boolean raining = prefs.getBoolean("is_raining", currentIsRaining);
        boolean isDay = prefs.getBoolean("is_day", currentIsDay);
        String summary = prefs.getString("summary", currentWeatherSummary);
        updateWeatherContext(tempC, code, raining, isDay, summary);
        this.currentHumidityPercent = humidity;
        this.currentWeatherSource = WeatherApiService.SOURCE_OFFLINE_CACHE;
    }

    /**
     * Mengambil cuaca terkini dari Open-Meteo API secara asynchronous sesuai koordinat aktif,
     * lalu memperbarui context repository & cache lokal.
     */
    public void refreshWeatherAsync(Context context, boolean forceRefresh) {
        final Context appContext = context != null ? context.getApplicationContext() : null;
        ensureWeatherCacheLoaded(appContext);

        long now = System.currentTimeMillis();
        if (!forceRefresh
                && WeatherApiService.SOURCE_OPEN_METEO.equals(currentWeatherSource)
                && (now - lastWeatherFetchMs) < WEATHER_REFRESH_INTERVAL_MS) {
            return;
        }
        if (!weatherFetchInFlight.compareAndSet(false, true)) {
            return;
        }

        final double targetLat = currentLat;
        final double targetLon = currentLon;
        weatherExecutor.execute(() -> {
            try {
                WeatherApiService.WeatherSnapshot snapshot =
                        weatherApiService.fetchCurrentWeather(targetLat, targetLon);
                applyWeatherSnapshot(snapshot);
                saveWeatherCache(appContext, snapshot);
                notifyWeatherListeners();
            } catch (Exception ignored) {
                // Offline/timeout: tetap pertahankan cache terakhir atau fallback default tanpa crash
                notifyWeatherListeners();
            } finally {
                weatherFetchInFlight.set(false);
            }
        });
    }

    public synchronized void applyWeatherSnapshot(WeatherApiService.WeatherSnapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        boolean prevIsRaining = this.currentIsRaining;
        float prevTempC = this.currentTempC;
        updateWeatherContext(
                snapshot.tempC,
                snapshot.weatherCode,
                snapshot.isRaining,
                snapshot.isDay,
                snapshot.getSummaryText()
        );
        this.currentHumidityPercent = snapshot.humidityPercent;
        this.currentWeatherSource = snapshot.source;
        this.lastWeatherFetchMs = snapshot.fetchedAtMs;
        // Perbarui baseline/alasan rekomendasi jika cuaca nyata berubah vs cache/default awal
        if (!places.isEmpty() && (!userHasAnalyzedManually
                || prevIsRaining != snapshot.isRaining
                || Math.abs(prevTempC - snapshot.tempC) >= 2.0f)) {
            scoreSynchronouslyOffline(activeMood, lastAnalysisPrompt, "");
        }
    }

    private void saveWeatherCache(Context appContext, WeatherApiService.WeatherSnapshot snapshot) {
        if (appContext == null || snapshot == null) {
            return;
        }
        appContext.getSharedPreferences(WEATHER_CACHE_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putBoolean("cache_v2", true)
                .putFloat("temp_c", snapshot.tempC)
                .putInt("humidity_percent", snapshot.humidityPercent)
                .putInt("weather_code", snapshot.weatherCode)
                .putBoolean("is_raining", snapshot.isRaining)
                .putBoolean("is_day", snapshot.isDay)
                .putString("summary", snapshot.getSummaryText())
                .putLong("fetched_at_ms", snapshot.fetchedAtMs)
                .apply();
    }

    private void notifyWeatherListeners() {
        Runnable dispatch = () -> {
            for (WeatherContextListener listener : weatherListeners) {
                listener.onWeatherContextUpdated();
            }
        };
        try {
            new Handler(Looper.getMainLooper()).post(dispatch);
        } catch (RuntimeException ignored) {
            dispatch.run();
        }
    }

    public void updateWeatherContext(float tempC, int weatherCode, boolean isRaining, boolean isDay, String summary) {
        this.currentTempC = tempC;
        this.currentWeatherCode = weatherCode;
        this.currentIsRaining = isRaining;
        this.currentIsDay = isDay;
        this.currentDayNight = isDay ? "Siang" : "Malam";
        if (summary != null && !summary.trim().isEmpty()) {
            this.currentWeatherSummary = summary.trim();
        }
    }

    public void updateAmbientLux(float lux) {
        if (!Float.isNaN(lux) && lux >= 0f) {
            this.currentAmbientLux = lux;
        }
    }

    /**
     * Memulihkan tema Light/Dark terakhir yang dipicu sensor cahaya, atau memakai Dark Mode
     * secara default pada malam hari sebelum ada bacaan cahaya terang (> 80 Lux).
     */
    public void restoreThemePreference(Context context) {
        if (context == null) {
            return;
        }
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(THEME_PREFS, Context.MODE_PRIVATE);
        int targetMode;
        if (prefs.contains(KEY_NIGHT_MODE)) {
            targetMode = prefs.getInt(KEY_NIGHT_MODE, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
        } else {
            targetMode = currentIsDay
                    ? AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                    : AppCompatDelegate.MODE_NIGHT_YES;
        }
        if (targetMode != AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                && AppCompatDelegate.getDefaultNightMode() != targetMode) {
            AppCompatDelegate.setDefaultNightMode(targetMode);
        }
    }

    /**
     * Memperbarui nilai Lux serta menerapkan Auto Dark Mode Hysteresis (<10 Dark, >80 Light,
     * 10-80 Deadband) dengan dwell debounce 1.2 dtk dan zero disk-write saat tema tidak berubah (BUG-SANTAP-015).
     */
    public String applyAmbientLightReading(Context context, float lux) {
        updateAmbientLux(lux);
        int currentMode = AppCompatDelegate.getDefaultNightMode();
        int nextMode = resolveHysteresisNightMode(lux, currentMode, currentIsDay);

        if (nextMode != currentMode) {
            long now = System.currentTimeMillis();
            if (pendingNightMode != nextMode) {
                pendingNightMode = nextMode;
                pendingNightModeSinceMs = now;
            } else if (now - pendingNightModeSinceMs >= LUX_THEME_DWELL_MS) {
                pendingNightMode = AppCompatDelegate.MODE_NIGHT_UNSPECIFIED;
                AppCompatDelegate.setDefaultNightMode(nextMode);
                if (context != null && (lux < 10f || lux > 80f)) {
                    context.getApplicationContext()
                            .getSharedPreferences(THEME_PREFS, Context.MODE_PRIVATE)
                            .edit()
                            .putInt(KEY_NIGHT_MODE, nextMode)
                            .apply();
                }
            }
        } else {
            pendingNightMode = AppCompatDelegate.MODE_NIGHT_UNSPECIFIED;
        }
        return describeAmbientLightMode(lux);
    }

    public static String describeAmbientLightMode(float lux) {
        if (lux < 10f) {
            return "Gelap (Dark Mode)";
        }
        if (lux > 80f) {
            return "Terang (Light Mode)";
        }
        return "Redup (Deadband)";
    }

    public static int resolveHysteresisNightMode(float lux, int currentMode, boolean isCurrentlyDay) {
        if (lux < 10f) {
            return AppCompatDelegate.MODE_NIGHT_YES;
        }
        if (lux > 80f) {
            return AppCompatDelegate.MODE_NIGHT_NO;
        }
        if (currentMode == AppCompatDelegate.MODE_NIGHT_UNSPECIFIED
                || currentMode == AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM) {
            return isCurrentlyDay ? AppCompatDelegate.MODE_NIGHT_NO : AppCompatDelegate.MODE_NIGHT_YES;
        }
        return currentMode;
    }

    public static boolean isDayByLocalClock() {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        return hour >= 6 && hour < 18;
    }

    public double getCurrentLat() { return currentLat; }
    public double getCurrentLon() { return currentLon; }
    public float getCurrentTempC() { return currentTempC; }
    public int getCurrentHumidityPercent() { return currentHumidityPercent; }
    public int getCurrentWeatherCode() { return currentWeatherCode; }
    public boolean isCurrentRaining() { return currentIsRaining; }
    public float getCurrentAmbientLux() { return currentAmbientLux; }
    public boolean isCurrentDay() { return currentIsDay; }
    public String getCurrentWeatherSource() { return currentWeatherSource; }

    public String getCurrentWeatherDetailText() {
        String sourceLabel;
        if (WeatherApiService.SOURCE_OPEN_METEO.equals(currentWeatherSource)) {
            sourceLabel = "Info Cuaca Terkini";
        } else if (WeatherApiService.SOURCE_OFFLINE_CACHE.equals(currentWeatherSource)) {
            sourceLabel = "Data Cuaca Tersimpan";
        } else {
            sourceLabel = "Perkiraan Cuaca";
        }
        return String.format(Locale.getDefault(), "Kelembapan: %d%% • %s",
                currentHumidityPercent, sourceLabel);
    }

    public String getCurrentWeatherSummary() { return currentWeatherSummary; }
    public void setCurrentWeatherSummary(String summary) {
        this.currentWeatherSummary = summary;
        if (summary != null) {
            String lower = summary.toLowerCase(Locale.ROOT);
            this.currentIsRaining = lower.contains("hujan") || lower.contains("gerimis") || lower.contains("rain");
        }
    }

    public String getCurrentDayNight() { return currentDayNight; }
    public void setCurrentDayNight(String dayNight) {
        this.currentDayNight = dayNight;
        this.currentIsDay = dayNight != null && dayNight.toLowerCase(Locale.ROOT).contains("siang");
    }

    public synchronized void recalculateDistances() {
        for (Place p : places) {
            double dist = haversineMeters(currentLat, currentLon, p.getLatitude(), p.getLongitude());
            p.setDistanceMeters(dist);
        }
        sortPlacesByDistance();
    }

    public synchronized void recalculateDistancesKeepingOrder() {
        for (Place p : places) {
            double dist = haversineMeters(currentLat, currentLon, p.getLatitude(), p.getLongitude());
            p.setDistanceMeters(dist);
        }
    }

    public synchronized void sortPlacesByDistance() {
        Collections.sort(places, (a, b) -> Double.compare(a.getDistanceMeters(), b.getDistanceMeters()));
    }

    /**
     * Metode sinkron kompatibel untuk fallback cepat offline berbasis ContextFusionScorer.
     */
    public synchronized void shuffleAndScoreForMood(String mood, String promptText) {
        scoreSynchronouslyOffline(mood, promptText, "");
    }

    private void scoreSynchronouslyOffline(String mood, String promptText, String initialFoodPref) {
        MoodAnalysisInput input = buildContextInput(mood, promptText, initialFoodPref);
        ParsedMoodIntent intent = offlineLexicon.analyze(input);
        List<ScoredPlace> scored = contextScorer.scoreAll(getCulinaryPlacesSnapshot(), input, intent);
        aiEngine.seedBaseline(input, intent, scored);
        applyScoredResultsToRepository(scored);
    }

    /**
     * Metode sinkron kompatibel untuk acak ulang cerdas (Weighted Shuffle Top-6).
     */
    public synchronized void randomizeRecommendations() {
        MoodAnalysisInput input = buildContextInput("santai", "", "");
        ParsedMoodIntent intent = offlineLexicon.analyze(input);
        List<ScoredPlace> scored = contextScorer.scoreAll(getCulinaryPlacesSnapshot(), input, intent);
        List<ScoredPlace> shuffled = contextScorer.weightedShuffleTopN(scored, 6, new Random());
        applyScoredResultsToRepository(shuffled);
    }

    public static double haversineMeters(double lat1, double lon1, double lat2, double lon2) {
        return ContextFusionScorer.calculateHaversineMeters(lat1, lon1, lat2, lon2);
    }
}
