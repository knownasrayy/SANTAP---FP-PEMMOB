package com.santap.app.ai;

import com.santap.app.ai.model.MoodAnalysisInput;
import com.santap.app.ai.model.ParsedMoodIntent;
import com.santap.app.data.remote.LlmApiService;
import com.santap.app.data.remote.LlmRequestResponse;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Verifikasi Paritas Python (Kaggle scikit-learn) vs Java 11 (LocalTrainedMoodModel)
 * serta pembuktian 3-Tier Confidence-Based Hybrid AI (hemat kuota Gemini API).
 */
public class KaggleModelParityVerificationTest {

    private static final String MODEL_PATH = "app/src/main/assets/santap_trained_model.json";
    private static final String GOLDEN_PATH = "kaggle/outputs/golden_parity_tests.json";

    public static void main(String[] args) throws Exception {
        long loadStart = System.nanoTime();
        LocalTrainedMoodModel model;
        try (FileInputStream fis = new FileInputStream(MODEL_PATH)) {
            model = LocalTrainedMoodModel.loadFromStream(fis);
        }
        long loadMs = (System.nanoTime() - loadStart) / 1_000_000L;
        System.out.println("[PASS] Loaded Kaggle model: " + model.getModelVersion()
                + " (vocab=" + model.getVocabSize()
                + ", threshold=" + model.getConfidenceThreshold()
                + ", load=" + loadMs + " ms)");

        testGoldenParityAgainstKagglePython(model);
        testThreeTierConfidenceRoutingSavesApiQuota(model);

        System.out.println("\n=== SEMUA VERIFIKASI PARITAS KAGGLE PYTHON vs JAVA 11 & 3-TIER HYBRID AI LULUS 100% ===");
    }

    private static void testGoldenParityAgainstKagglePython(LocalTrainedMoodModel model) throws IOException {
        String json = new String(Files.readAllBytes(Paths.get(GOLDEN_PATH)), StandardCharsets.UTF_8);
        Matcher m = Pattern.compile("\\{([^{}]+)\\}").matcher(json);

        int count = 0;
        float maxEmoDiff = 0f;
        float maxBudDiff = 0f;
        long totalInferNs = 0L;

        while (m.find()) {
            String block = m.group(1);
            String prompt = extractString(block, "prompt");
            String pyEmotion = extractString(block, "emotion");
            float pyEmoConf = (float) extractDouble(block, "emotion_confidence");
            String pyFoodTemp = extractString(block, "food_temp");
            String pyAtmosphere = extractString(block, "atmosphere");
            boolean pyIsHemat = extractBoolean(block, "is_hemat");
            float pyHematProb = (float) extractDouble(block, "hemat_prob");

            long t0 = System.nanoTime();
            LocalTrainedMoodModel.Prediction pred = model.predict(prompt);
            totalInferNs += (System.nanoTime() - t0);

            float emoDiff = Math.abs(pred.emotionConfidence - pyEmoConf);
            float budDiff = Math.abs(pred.hematProbability - pyHematProb);
            maxEmoDiff = Math.max(maxEmoDiff, emoDiff);
            maxBudDiff = Math.max(maxBudDiff, budDiff);

            assertEquals(pyEmotion, pred.emotion, "Emotion mismatch untuk: " + prompt);
            assertEquals(pyFoodTemp, pred.foodTemp, "FoodTemp mismatch untuk: " + prompt);
            assertEquals(pyAtmosphere, pred.atmosphere, "Atmosphere mismatch untuk: " + prompt);
            assertEquals(pyIsHemat, pred.isHemat, "isHemat mismatch untuk: " + prompt);
            assertTrue(emoDiff < 0.001f, "Emotion confidence diff terlalu besar: " + emoDiff);
            assertTrue(budDiff < 0.001f, "Hemat prob diff terlalu besar: " + budDiff);
            count++;
        }

        assertTrue(count >= 10, "Minimal 10 golden test cases, ditemukan: " + count);
        double avgInferMs = (totalInferNs / 1_000_000.0) / count;
        System.out.printf(java.util.Locale.ROOT,
                "[PASS] Test 1 (Paritas Eksak Kaggle Python vs Java 11): %d/%d cocok 100%% (maxEmoDiff=%.6f, maxBudDiff=%.6f, avgInfer=%.2f ms)%n",
                count, count, maxEmoDiff, maxBudDiff, avgInferMs);
        assertTrue(avgInferMs < 20.0, "Rata-rata inferensi lokal harus < 20 ms");
    }

    private static void testThreeTierConfidenceRoutingSavesApiQuota(LocalTrainedMoodModel model) {
        AtomicInteger geminiCalls = new AtomicInteger(0);
        LlmApiService spyGemini = new LlmApiService("dummy_key", LlmApiService.DEFAULT_MODEL, 1000) {
            @Override
            public LlmRequestResponse.MoodLlmResult analyzeFreeText(MoodAnalysisInput input) {
                geminiCalls.incrementAndGet();
                return new LlmRequestResponse.MoodLlmResult("stres", "warm", "indoor_cozy", 2, "eskalasi gemini");
            }
        };

        HybridMoodAnalyzer analyzer = new HybridMoodAnalyzer(spyGemini, new OfflineMoodLexicon(), model);

        // 1. Prompt jelas -> Model ML Kaggle yakin (conf ~0.89 >= 0.65) -> 0 panggilan Gemini API!
        MoodAnalysisInput clearPrompt = new MoodAnalysisInput();
        clearPrompt.rawText = "lagi capek banget abis praktikum, hujan, butuh yang berkuah hangat dan murah";
        ParsedMoodIntent res1 = analyzer.analyze(clearPrompt, true);
        assertEquals(ParsedMoodIntent.SOURCE_LOCAL_ML, res1.analysisSource, "Prompt jelas harus pakai local_ml_model");
        assertEquals("lelah", res1.detectedEmotion, "Emotion harus lelah");
        assertEquals("hot_soup", res1.preferredFoodTemp, "Food temp harus hot_soup");
        assertEquals(1, res1.maxPriceTier, "Budget harus hemat (1)");
        assertEquals(0, geminiCalls.get(), "Gemini API TIDAK boleh dipanggil bila ML lokal sudah yakin!");

        // 2. Prompt sangat ambigu/out-of-vocab -> confidence rendah -> eskalasi otomatis ke Gemini API!
        MoodAnalysisInput ambiguousPrompt = new MoodAnalysisInput();
        ambiguousPrompt.rawText = "hmm entah kenapa suasana rasanya unik banget hari ini";
        ParsedMoodIntent res2 = analyzer.analyze(ambiguousPrompt, true);
        assertEquals(ParsedMoodIntent.SOURCE_LLM_API, res2.analysisSource, "Prompt ambigu saat online harus eskalasi ke Gemini");
        assertEquals(1, geminiCalls.get(), "Gemini API harus terpanggil tepat 1 kali untuk prompt ambigu");

        // 3. Mode LOCAL_ML_ONLY -> tetap 0 panggilan Gemini meskipun prompt ambigu
        analyzer.setRoutingMode(HybridMoodAnalyzer.RoutingMode.LOCAL_ML_ONLY);
        ParsedMoodIntent res3 = analyzer.analyze(ambiguousPrompt, true);
        assertTrue(!ParsedMoodIntent.SOURCE_LLM_API.equals(res3.analysisSource), "LOCAL_ML_ONLY tidak boleh panggil Gemini");
        assertEquals(1, geminiCalls.get(), "Total panggilan Gemini tetap 1");

        System.out.println("[PASS] Test 2 (3-Tier Confidence Routing): Prompt jelas = 0 API call (local_ml_model), "
                + "prompt ambigu = eskalasi Gemini (1 call), mode LOCAL_ML_ONLY = 0 call.");
    }

    private static String extractString(String block, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*\"([^\"]*)\"").matcher(block);
        if (!m.find()) throw new IllegalStateException("Missing string key: " + key);
        return m.group(1);
    }

    private static double extractDouble(String block, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?)").matcher(block);
        if (!m.find()) throw new IllegalStateException("Missing double key: " + key);
        return Double.parseDouble(m.group(1));
    }

    private static boolean extractBoolean(String block, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*(true|false)").matcher(block);
        if (!m.find()) throw new IllegalStateException("Missing boolean key: " + key);
        return Boolean.parseBoolean(m.group(1));
    }

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) throw new AssertionError("ASSERTION FAILED: " + msg);
    }

    private static void assertEquals(Object expected, Object actual, String msg) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError("ASSERTION FAILED: " + msg + " (expected=" + expected + ", actual=" + actual + ")");
        }
    }
}
