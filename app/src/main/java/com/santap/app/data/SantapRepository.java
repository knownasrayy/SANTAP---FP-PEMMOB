package com.santap.app.data;

import android.content.Context;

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

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * Local Single Source of Truth (SSOT) Repository for UI/UX, Seed Culinary POIs (36 Surabaya/ITS POIs),
 * Live Sensor Context, and Hybrid AI Engine (Gemini API + Offline Fallback).
 */
public class SantapRepository {
    public static final double DEFAULT_LAT = -7.2820; // Kawasan Kampus ITS Sukolilo, Surabaya
    public static final double DEFAULT_LON = 112.7944;
    private static final String ASSETS_SEED_FILE = "seed_places_surabaya.json";
    private static final String ASSETS_ML_MODEL_FILE = "santap_trained_model.json";
    private static final int DEFAULT_LOCAL_USER_ID = 1;

    public interface AiAnalysisCallback {
        void onComplete(SantapAiEngine.AnalysisResult result);
    }

    private static SantapRepository instance;
    private final List<Place> places = new ArrayList<>();
    private final List<AiHistoryItem> aiHistory = new ArrayList<>();
    private final AiSessionLogger.InMemory sessionLogger = new AiSessionLogger.InMemory();
    private final OfflineMoodLexicon offlineLexicon = new OfflineMoodLexicon();
    private final ContextFusionScorer contextScorer = new ContextFusionScorer();
    private final HybridMoodAnalyzer hybridAnalyzer;
    private final SantapAiEngine aiEngine;

    private int nextPlaceId = 100;
    private boolean assetsSeedLoaded = false;
    private boolean localMlModelLoaded = false;
    private Place pendingRoutePlace = null;

    // Live context state (diperbarui dari MapCompassFragment / SensorDashboardFragment / Open-Meteo)
    private double currentLat = DEFAULT_LAT;
    private double currentLon = DEFAULT_LON;
    private float currentTempC = 26.0f;
    private int currentWeatherCode = 61;
    private boolean currentIsRaining = true;
    private float currentAmbientLux = 30.0f;
    private boolean currentIsDay = false;
    private String currentWeatherSummary = "26°C • Hujan Ringan";
    private String currentDayNight = "Malam";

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
        ensureLocalMlModelLoaded(context);
        if (assetsSeedLoaded) {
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
                // Langsung beri skor awal sesuai konteks saat ini agar tampilan awal rapi
                scoreSynchronouslyOffline("lelah", "", "");
            }
        } catch (Exception ignored) {
            // Tetap aman menggunakan 8 fallback seed jika asset gagal dibaca
        }
        return added;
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
        MoodAnalysisInput input = buildContextInput(selectedMood, promptText, initialFoodPref);
        List<Place> snapshot = new ArrayList<>(places);

        aiEngine.analyzeAndRankAsync(DEFAULT_LOCAL_USER_ID, input, snapshot, isOnline, result -> {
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
        return custom;
    }

    public Place getPlaceById(int id) {
        for (Place p : places) {
            if (p.getId() == id) return p;
        }
        return places.isEmpty() ? null : places.get(0);
    }

    public List<Place> getFavoritePlaces() {
        List<Place> favs = new ArrayList<>();
        for (Place p : places) {
            if (p.isFavorite()) favs.add(p);
        }
        return favs;
    }

    public List<AiHistoryItem> getAiHistory() {
        return aiHistory;
    }

    public synchronized void addAiHistory(AiHistoryItem item) {
        aiHistory.add(0, item);
    }

    public List<MoodSessionLog> getMoodSessionLogs() {
        return sessionLogger.getSessions();
    }

    public List<RecommendationLog> getRecommendationLogs() {
        return sessionLogger.getRecommendations();
    }

    public void updateLocation(double lat, double lon) {
        this.currentLat = lat;
        this.currentLon = lon;
        recalculateDistancesKeepingOrder();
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

    public double getCurrentLat() { return currentLat; }
    public double getCurrentLon() { return currentLon; }
    public float getCurrentTempC() { return currentTempC; }
    public boolean isCurrentRaining() { return currentIsRaining; }
    public float getCurrentAmbientLux() { return currentAmbientLux; }
    public boolean isCurrentDay() { return currentIsDay; }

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
        List<ScoredPlace> scored = contextScorer.scoreAll(places, input, intent);
        aiEngine.seedBaseline(input, intent, scored);
        applyScoredResultsToRepository(scored);
    }

    /**
     * Metode sinkron kompatibel untuk acak ulang cerdas (Weighted Shuffle Top-6).
     */
    public synchronized void randomizeRecommendations() {
        MoodAnalysisInput input = buildContextInput("santai", "", "");
        ParsedMoodIntent intent = offlineLexicon.analyze(input);
        List<ScoredPlace> scored = contextScorer.scoreAll(places, input, intent);
        List<ScoredPlace> shuffled = contextScorer.weightedShuffleTopN(scored, 6, new Random());
        applyScoredResultsToRepository(shuffled);
    }

    public static double haversineMeters(double lat1, double lon1, double lat2, double lon2) {
        return ContextFusionScorer.calculateHaversineMeters(lat1, lon1, lat2, lon2);
    }
}
