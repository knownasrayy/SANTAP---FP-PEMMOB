package com.santap.app.ai;

import com.santap.app.ai.logging.AiSessionLogger;
import com.santap.app.ai.model.MoodAnalysisInput;
import com.santap.app.ai.model.ParsedMoodIntent;
import com.santap.app.data.model.Place;
import com.santap.app.data.remote.LlmApiService;
import com.santap.app.data.remote.LlmRequestResponse;

import java.io.FileInputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Verifikasi mandiri Tahap 2 (M2 - 1 Des 2026):
 * - Parsing JSON respons Gemini / Vertex AI
 * - Orkestrasi HybridMoodAnalyzer (Emoji cepat, Offline, Error Fallback, & Live API dari local.properties)
 * - SantapAiEngine async ExecutorService, Shake debounce 1000 ms, Reset Filter, & Async Logging
 */
public class HybridAiEngineVerificationTest {

    public static void main(String[] args) throws Exception {
        testParseGeminiEnvelopeJson();
        testHybridRoutingAndFallback();
        testAsyncEngineShakeDebounceAndLogging();
        testLiveLlmApiFromLocalProperties();
        System.out.println("\n=== SEMUA VERIFIKASI TAHAP 2 (HYBRID LLM, SHAKE & LOGGING) LULUS ===");
    }

    private static void testParseGeminiEnvelopeJson() throws IOException {
        String sampleEnvelope = "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":"
                + "\"{\\\"emotion\\\":\\\"lelah\\\",\\\"food_temp\\\":\\\"hot_soup\\\","
                + "\\\"atmosphere\\\":\\\"indoor_cozy\\\",\\\"max_price\\\":1,"
                + "\\\"reason_hint\\\":\\\"capek ingin kuah hangat murah\\\"}\"}]}}]}";

        LlmRequestResponse.MoodLlmResult parsed = LlmApiService.parseResponseJson(sampleEnvelope);
        assertEquals("lelah", parsed.emotion, "Parsed emotion");
        assertEquals("hot_soup", parsed.foodTemp, "Parsed food_temp");
        assertEquals("indoor_cozy", parsed.atmosphere, "Parsed atmosphere");
        assertEquals(1, parsed.maxPrice, "Parsed max_price");
        System.out.println("[PASS] Test 1 (Gemini JSON Envelope Parser): Valid.");
    }

    private static void testHybridRoutingAndFallback() {
        // 1. Emoji cepat harus langsung offline_fallback
        LlmApiService failingService = new LlmApiService("dummy_invalid_key", LlmApiService.DEFAULT_MODEL, 500) {
            @Override
            public LlmRequestResponse.MoodLlmResult analyzeFreeText(MoodAnalysisInput input) throws IOException {
                throw new IOException("Simulated timeout/network error");
            }
        };
        HybridMoodAnalyzer analyzer = new HybridMoodAnalyzer(failingService);

        MoodAnalysisInput emojiInput = new MoodAnalysisInput();
        emojiInput.selectedEmoji = "hemat";
        ParsedMoodIntent emojiIntent = analyzer.analyze(emojiInput, true);
        assertEquals(ParsedMoodIntent.SOURCE_OFFLINE_FALLBACK, emojiIntent.analysisSource, "Emoji harus offline");
        assertEquals("hemat", emojiIntent.detectedEmotion, "Emoji hemat");

        // 2. Prompt bebas saat LLM error/timeout harus fallback mulus tanpa crash
        MoodAnalysisInput textInput = new MoodAnalysisInput();
        textInput.rawText = "lagi capek banget butuh yang berkuah hangat dan murah";
        ParsedMoodIntent fallbackIntent = analyzer.analyze(textInput, true);
        assertEquals(ParsedMoodIntent.SOURCE_OFFLINE_FALLBACK, fallbackIntent.analysisSource, "Error harus fallback");
        assertEquals("lelah", fallbackIntent.detectedEmotion, "Fallback emotion lelah");
        assertEquals("hot_soup", fallbackIntent.preferredFoodTemp, "Fallback hot_soup");
        assertEquals(1, fallbackIntent.maxPriceTier, "Fallback maxPrice 1");
        System.out.println("[PASS] Test 2 (Hybrid Routing & Automatic Offline Fallback): Valid.");
    }

    private static void testAsyncEngineShakeDebounceAndLogging() throws InterruptedException {
        AiSessionLogger.InMemory logger = new AiSessionLogger.InMemory();
        HybridMoodAnalyzer analyzer = new HybridMoodAnalyzer(null);
        SantapAiEngine engine = new SantapAiEngine(analyzer, new ContextFusionScorer(), logger);

        List<Place> samplePlaces = Arrays.asList(
                new Place(1, "Bakso Pak Djo", "bakmi_kuah", -7.2892, 112.8004, "Keputih", 1, true, false,
                        "hot_soup", "lelah,hemat,lapar", "rain,cool,night", "dim_cozy", "", 4.6f),
                new Place(2, "Mie Ayam Cak Man", "bakmi_kuah", -7.2856, 112.7905, "Gebang", 1, true, false,
                        "hot_soup", "lelah,hemat,lapar", "rain,cool,night", "any", "", 4.5f),
                new Place(3, "Nakoa Cafe", "kafe", -7.2899, 112.7968, "Keputih", 2, true, true,
                        "cold_fresh", "nugas,stres,santai", "hot,day,night", "dim_cozy", "", 4.7f)
        );

        MoodAnalysisInput input = new MoodAnalysisInput();
        input.rawText = "capek hujan pengen kuah murah";
        input.userLat = -7.2855;
        input.userLon = 112.7948;
        input.weatherTempC = 24.0f;
        input.isRaining = true;
        input.isDay = false;
        input.ambientLux = 8.0f;

        CountDownLatch latch1 = new CountDownLatch(1);
        AtomicReference<SantapAiEngine.AnalysisResult> ref1 = new AtomicReference<>();
        engine.analyzeAndRankAsync(101, input, samplePlaces, false, res -> {
            ref1.set(res);
            latch1.countDown();
        });
        assertTrue(latch1.await(2, TimeUnit.SECONDS), "Async analyze harus selesai < 2s");
        assertTrue(ref1.get() != null && !ref1.get().scoredPlaces.isEmpty(), "Hasil tidak boleh kosong");
        assertEquals(1, logger.getSessions().size(), "1 mood_session harus tersimpan");
        assertTrue(!logger.getRecommendations().isEmpty(), "recommendation_logs harus tersimpan");

        // Uji Shake + Debounce 1000 ms
        CountDownLatch latchShake = new CountDownLatch(1);
        AtomicReference<SantapAiEngine.AnalysisResult> refShake = new AtomicReference<>();
        engine.onShakeDetected(101, res -> {
            refShake.set(res);
            latchShake.countDown();
        });
        // Panggilan kedua langsung dalam < 1000 ms harus diabaikan oleh debounce
        AtomicReference<Boolean> secondShakeCalled = new AtomicReference<>(false);
        engine.onShakeDetected(101, res -> secondShakeCalled.set(true));

        assertTrue(latchShake.await(2, TimeUnit.SECONDS), "Shake pertama harus diproses");
        assertTrue(refShake.get().triggeredByShake, "triggeredByShake harus true");
        assertTrue(!secondShakeCalled.get(), "Shake kedua dalam <1000 ms harus ter-debounce");

        // Uji Reset Filter
        assertEquals(samplePlaces.size(), engine.resetFilterAndRestoreOrder().size(), "Reset filter restore list");
        engine.shutdown();
        System.out.println("[PASS] Test 3 (SantapAiEngine Async, Shake Debounce 1000 ms & Room Logging): Valid.");
    }

    private static void testLiveLlmApiFromLocalProperties() {
        Properties props = new Properties();
        try (FileInputStream fis = new FileInputStream("local.properties")) {
            props.load(fis);
        } catch (IOException e) {
            System.out.println("[SKIP] Test 4 (Live LLM API): local.properties tidak ditemukan.");
            return;
        }
        String apiKey = props.getProperty("LLM_API_KEY", "").trim();
        String model = props.getProperty("LLM_MODEL", LlmApiService.DEFAULT_MODEL).trim();
        if (apiKey.isEmpty()) {
            System.out.println("[SKIP] Test 4 (Live LLM API): LLM_API_KEY kosong.");
            return;
        }

        LlmApiService probeService = new LlmApiService(apiKey, model, 8000);
        LlmApiService service = new LlmApiService(apiKey, model, LlmApiService.DEFAULT_TIMEOUT_MS);
        HybridMoodAnalyzer analyzer = new HybridMoodAnalyzer(service);

        MoodAnalysisInput input = new MoodAnalysisInput();
        input.rawText = "lagi capek banget abis praktikum, hujan, butuh yang berkuah hangat dan murah";
        input.weatherTempC = 24.0f;
        input.isRaining = true;
        input.isDay = false;
        input.ambientLux = 10.0f;

        try {
            long directStart = System.currentTimeMillis();
            LlmRequestResponse.MoodLlmResult direct = probeService.analyzeFreeText(input);
            long directMs = System.currentTimeMillis() - directStart;
            System.out.println("[INFO] Direct LLM API OK (" + directMs + " ms): emotion=" + direct.emotion
                    + ", food_temp=" + direct.foodTemp + ", atmosphere=" + direct.atmosphere
                    + ", max_price=" + direct.maxPrice + ", hint=" + direct.reasonHint);
        } catch (IOException ex) {
            System.out.println("[WARN] Direct LLM API failed (will test fallback): " + ex.getMessage());
        }

        long startMs = System.currentTimeMillis();
        ParsedMoodIntent intent = analyzer.analyze(input, true);
        long elapsedMs = System.currentTimeMillis() - startMs;

        assertTrue(intent != null && intent.detectedEmotion != null, "Intent tidak boleh null");
        System.out.println("[PASS] Test 4 (Hybrid Live/Fallback Test): source=" + intent.analysisSource
                + ", emotion=" + intent.detectedEmotion
                + ", food_temp=" + intent.preferredFoodTemp
                + ", max_price=" + intent.maxPriceTier
                + ", elapsed=" + elapsedMs + " ms.");
    }

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) {
            throw new AssertionError("ASSERTION FAILED: " + msg);
        }
    }

    private static void assertEquals(Object expected, Object actual, String msg) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError("ASSERTION FAILED: " + msg
                    + " (expected=" + expected + ", actual=" + actual + ")");
        }
    }
}
