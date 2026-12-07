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

    public interface WeatherContextListener {
        void onWeatherContextUpdated();
    }

    private static SantapRepository instance;
    private final List<Place> places = new ArrayList<>();
    private final List<AiHistoryItem> aiHistory = new ArrayList<>();
    private final AiSessionLogger.InMemory sessionLogger = new AiSessionLogger.InMemory();
    private final OfflineMoodLexicon offlineLexicon = new OfflineMoodLexicon();
    private final ContextFusionScorer contextScorer = new ContextFusionScorer();
    private final HybridMoodAnalyzer hybridAnalyzer;
    private final SantapAiEngine aiEngine;
    private final WeatherApiService weatherApiService = new WeatherApiService();
    private final ExecutorService weatherExecutor = Executors.newSingleThreadExecutor();
    private final AtomicBoolean weatherFetchInFlight = new AtomicBoolean(false);
    private final Set<WeatherContextListener> weatherListeners = new CopyOnWriteArraySet<>();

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

    // Live context state (diperbarui dari MapCompassFragment / SensorDashboardFragment / Open-Meteo)
    private double currentLat = DEFAULT_LAT;
    private double currentLon = DEFAULT_LON;
    private float currentLocationAccuracyMeters = -1f;
    private long currentLocationTimestampMs = 0L;
    private boolean hasRealLocationFix = false;
    private String currentLocationSource = "Default Surabaya";
    private boolean currentGpsProviderEnabled = true;
    private float currentTempC = 26.0f;
    private int currentHumidityPercent = 82;
    private int currentWeatherCode = 61;
    private boolean currentIsRaining = true;
    private float currentAmbientLux = 30.0f;
    private boolean currentIsDay = isDayByLocalClock();
    private String currentWeatherSummary = "26°C • Hujan Ringan";
    private String currentDayNight = currentIsDay ? "Siang" : "Malam";
    private String currentWeatherSource = WeatherApiService.SOURCE_OFFLINE_DEFAULT;

    private SantapRepository() {
        LlmApiService llmService = new LlmApiService(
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
                "33°C • Cerah Terik • Siang", "Nakoa Cafe Keputih", 88));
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
        boolean hasPromptText = promptText != null && !promptText.trim().isEmpty();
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
        // Pastikan baseline sudah tersedia sebelum shake pertama kali
        if (places.isEmpty()) {
            return;
        }
        userHasAnalyzedManually = true;
        aiEngine.onShakeDetected(DEFAULT_LOCAL_USER_ID, result -> {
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
        Map<Integer, ScoredPlace> byId = new HashMap<>();
        List<Place> reordered = new ArrayList<>(scoredPlaces.size());
        for (ScoredPlace sp : scoredPlaces) {
            sp.place.setAiScore(Math.round(sp.totalScore));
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
        places.clear();
        places.addAll(reordered);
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
        String sourceTag;
        if (result.triggeredByShake) {
            sourceTag = "Shake";
        } else if (ParsedMoodIntent.SOURCE_LLM_API.equals(top.analysisSource)) {
            sourceTag = "Gemini AI";
        } else if (ParsedMoodIntent.SOURCE_LOCAL_ML.equals(top.analysisSource)) {
            sourceTag = "ML Kaggle";
        } else {
            sourceTag = "Offline";
        }

        String moodTitle = (selectedMood != null && !selectedMood.trim().isEmpty())
                ? selectedMood.trim()
                : (result.intent != null ? capitalize(result.intent.detectedEmotion) : "Santai");
        String inputLabel = (promptText == null || promptText.trim().isEmpty())
                ? moodTitle + " (" + sourceTag + ")"
                : moodTitle + " • \"" + promptText.trim() + "\" (" + sourceTag + ")";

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
        if (!prefs.contains("summary")) {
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
        // Perbarui baseline rekomendasi awal agar selaras cuaca Open-Meteo terkini (BUG-SANTAP-014)
        if (!userHasAnalyzedManually && !places.isEmpty()) {
            scoreSynchronouslyOffline("lelah", "", "");
        }
    }

    private void saveWeatherCache(Context appContext, WeatherApiService.WeatherSnapshot snapshot) {
        if (appContext == null || snapshot == null) {
            return;
        }
        appContext.getSharedPreferences(WEATHER_CACHE_PREFS, Context.MODE_PRIVATE)
                .edit()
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
            sourceLabel = "Open-Meteo API";
        } else if (WeatherApiService.SOURCE_OFFLINE_CACHE.equals(currentWeatherSource)) {
            sourceLabel = "Cache Offline Open-Meteo";
        } else {
            sourceLabel = "Default Offline";
        }
        return String.format(Locale.getDefault(), "Kelembapan: %d%% • Sumber: %s",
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
