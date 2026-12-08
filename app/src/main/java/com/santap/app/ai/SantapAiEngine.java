package com.santap.app.ai;

import com.santap.app.ai.logging.AiSessionLogger;
import com.santap.app.ai.model.MoodAnalysisInput;
import com.santap.app.ai.model.ParsedMoodIntent;
import com.santap.app.ai.model.ScoredPlace;
import com.santap.app.data.model.MoodSessionLog;
import com.santap.app.data.model.Place;
import com.santap.app.data.model.RecommendationLog;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Facade utama Fitur 1 (Analisis Mood, Rekomendasi AI, Shake Acak Ulang/Reset, & Async Logging).
 * Siap dipanggil langsung dari SantapViewModel (Java 11 + LiveData + ExecutorService).
 */
public class SantapAiEngine {

    public static final long SHAKE_DEBOUNCE_MS = 1000L;
    private static final int MAX_LOGGED_RECOMMENDATIONS = 5;

    public interface Callback {
        void onResult(AnalysisResult result);
    }

    public static class AnalysisResult {
        public final ParsedMoodIntent intent;
        public final List<ScoredPlace> scoredPlaces;
        public final long elapsedMs;
        public final boolean triggeredByShake;
        public final long sessionId;

        public AnalysisResult(
                ParsedMoodIntent intent,
                List<ScoredPlace> scoredPlaces,
                long elapsedMs,
                boolean triggeredByShake,
                long sessionId
        ) {
            this.intent = intent;
            this.scoredPlaces = scoredPlaces;
            this.elapsedMs = elapsedMs;
            this.triggeredByShake = triggeredByShake;
            this.sessionId = sessionId;
        }
    }

    private final HybridMoodAnalyzer analyzer;
    private final ContextFusionScorer scorer;
    private final AiSessionLogger sessionLogger;
    private final ExecutorService executor;
    private final Random random;

    private volatile MoodAnalysisInput lastInput;
    private volatile ParsedMoodIntent lastIntent;
    private volatile List<ScoredPlace> lastBaselineResults = new ArrayList<>();
    private volatile long lastSessionId = -1L;
    private volatile long lastShakeTimeMs = 0L;

    public SantapAiEngine(
            HybridMoodAnalyzer analyzer,
            ContextFusionScorer scorer,
            AiSessionLogger sessionLogger
    ) {
        this(analyzer, scorer, sessionLogger, Executors.newSingleThreadExecutor(), new Random());
    }

    public SantapAiEngine(
            HybridMoodAnalyzer analyzer,
            ContextFusionScorer scorer,
            AiSessionLogger sessionLogger,
            ExecutorService executor,
            Random random
    ) {
        this.analyzer = analyzer;
        this.scorer = scorer != null ? scorer : new ContextFusionScorer();
        this.sessionLogger = sessionLogger != null ? sessionLogger : new AiSessionLogger.InMemory();
        this.executor = executor != null ? executor : Executors.newSingleThreadExecutor();
        this.random = random != null ? random : new Random();
    }

    /**
     * Menjalankan analisis mood + penilaian semua POI + pencatatan Room DB secara asynchronous.
     */
    public void analyzeAndRankAsync(
            int userId,
            MoodAnalysisInput input,
            List<Place> places,
            boolean isOnline,
            Callback callback
    ) {
        executor.execute(() -> {
            long startNs = System.nanoTime();
            ParsedMoodIntent intent = analyzer.analyze(input, isOnline);
            List<ScoredPlace> baseline = scorer.scoreAll(places, input, intent);

            List<ScoredPlace> displayed = (input != null && (input.filterMaxPriceTier > 0 || input.maxRadiusMeters > 0))
                    ? scorer.applyFilter(baseline, input.maxRadiusMeters, input.filterMaxPriceTier)
                    : baseline;
            if (displayed.isEmpty()) {
                displayed = baseline;
            }

            long sessionId = logSessionAndTopResults(userId, input, intent, displayed, false);
            this.lastInput = input;
            this.lastIntent = intent;
            this.lastBaselineResults = new ArrayList<>(baseline);
            this.lastSessionId = sessionId;

            long elapsedMs = (System.nanoTime() - startNs) / 1_000_000L;
            if (callback != null) {
                callback.onResult(new AnalysisResult(intent, displayed, elapsedMs, false, sessionId));
            }
        });
    }

    /**
     * Dipanggil saat Sensor 2 (Accelerometer) mendeteksi guncangan (Delta g > 12 m/s^2).
     * Menerapkan debounce 1000 ms, melakukan Weighted Shuffle pada Top-6, dan mencatat log shake.
     */
    public void onShakeDetected(int userId, Callback callback) {
        onShakeDetected(userId, false, callback);
    }

    public void onShakeDetected(int userId, boolean bypassDebounce, Callback callback) {
        long now = System.currentTimeMillis();
        if (!bypassDebounce && (now - lastShakeTimeMs < SHAKE_DEBOUNCE_MS)) {
            return;
        }
        lastShakeTimeMs = now;

        executor.execute(() -> {
            if (lastBaselineResults == null || lastBaselineResults.isEmpty()) {
                return;
            }
            long startNs = System.nanoTime();
            List<ScoredPlace> shuffled = scorer.weightedShuffleTopN(lastBaselineResults, 6, random);
            long sessionId = lastSessionId;
            if (sessionId <= 0 && lastInput != null && lastIntent != null) {
                sessionId = logSessionAndTopResults(userId, lastInput, lastIntent, shuffled, true);
            } else if (!shuffled.isEmpty()) {
                List<RecommendationLog> shakeLog = new ArrayList<>();
                shakeLog.add(toRecommendationLog(sessionId, shuffled.get(0), true));
                sessionLogger.insertRecommendationLogs(shakeLog);
            }
            long elapsedMs = (System.nanoTime() - startNs) / 1_000_000L;
            if (callback != null) {
                callback.onResult(new AnalysisResult(lastIntent, shuffled, elapsedMs, true, sessionId));
            }
        });
    }

    /**
     * Mengisi baseline awal agar fitur Shake langsung bekerja bahkan sebelum user menekan tombol Analisis.
     */
    public void seedBaseline(
            MoodAnalysisInput input,
            ParsedMoodIntent intent,
            List<ScoredPlace> baseline
    ) {
        this.lastInput = input;
        this.lastIntent = intent;
        this.lastBaselineResults = baseline != null ? new ArrayList<>(baseline) : new ArrayList<>();
    }

    /**
     * Reset filter & kembalikan daftar ke urutan skor deterministik default.
     */
    public List<ScoredPlace> resetFilterAndRestoreOrder() {
        if (lastInput != null) {
            lastInput.filterMaxPriceTier = 0;
            lastInput.maxRadiusMeters = MoodAnalysisInput.DEFAULT_MAX_RADIUS_METERS;
        }
        return new ArrayList<>(lastBaselineResults);
    }

    public void shutdown() {
        executor.shutdown();
    }

    private long logSessionAndTopResults(
            int userId,
            MoodAnalysisInput input,
            ParsedMoodIntent intent,
            List<ScoredPlace> results,
            boolean triggeredByShake
    ) {
        MoodSessionLog session = new MoodSessionLog();
        session.userId = userId;
        session.timestampMs = System.currentTimeMillis();
        session.rawMoodInput = input != null && input.hasFreeText()
                ? input.rawText.trim()
                : (input != null && input.hasSelectedEmoji() ? input.selectedEmoji : "");
        session.detectedEmotion = intent != null ? intent.detectedEmotion : "santai";
        session.userLat = input != null ? input.userLat : -7.2575;
        session.userLon = input != null ? input.userLon : 112.7521;
        session.weatherTempC = input != null ? input.weatherTempC : 29.0f;
        session.weatherCode = input != null ? input.weatherCode : 0;
        session.isRaining = input != null && input.isRaining;
        session.ambientLux = input != null ? input.ambientLux : 250.0f;
        session.dayNightContext = input != null ? input.getDayNightContext() : "siang";
        session.lightContext = input != null ? input.getLightContext() : "terang";
        session.analysisSource = intent != null ? intent.analysisSource : ParsedMoodIntent.SOURCE_OFFLINE_FALLBACK;

        long sessionId = sessionLogger.insertMoodSession(session);
        int limit = Math.min(MAX_LOGGED_RECOMMENDATIONS, results != null ? results.size() : 0);
        List<RecommendationLog> recLogs = new ArrayList<>(limit);
        for (int i = 0; i < limit; i++) {
            recLogs.add(toRecommendationLog(sessionId, results.get(i), triggeredByShake));
        }
        sessionLogger.insertRecommendationLogs(recLogs);
        return sessionId;
    }

    private RecommendationLog toRecommendationLog(long sessionId, ScoredPlace item, boolean triggeredByShake) {
        RecommendationLog log = new RecommendationLog();
        log.sessionId = sessionId;
        log.placeId = item.place.id;
        log.totalScore = item.totalScore;
        log.distanceMeters = item.distanceMeters;
        log.aiReason = item.aiReason;
        log.triggeredByShake = triggeredByShake;
        return log;
    }
}
