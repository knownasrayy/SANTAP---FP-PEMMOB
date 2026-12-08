package com.santap.app.eval;

import com.santap.app.ai.ContextFusionScorer;
import com.santap.app.ai.HybridMoodAnalyzer;
import com.santap.app.ai.LocalTrainedMoodModel;
import com.santap.app.ai.OfflineMoodLexicon;
import com.santap.app.ai.model.MoodAnalysisInput;
import com.santap.app.ai.model.ParsedMoodIntent;
import com.santap.app.ai.model.ScoredPlace;
import com.santap.app.data.model.Place;
import com.santap.app.data.remote.LlmApiService;
import com.santap.app.data.remote.LlmRequestResponse;

import java.io.BufferedWriter;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure Java 11 End-to-End Trace Capture Harness for SANTAP Hybrid AI + Live Gemini 3.5 Flash.
 * Executes the exact production AI pipeline classes and writes full JSONL traces to evals/santap_traces.jsonl.
 */
public class SantapTraceRunner {

    private static final String MODEL_PATH = "app/src/main/assets/santap_trained_model.json";
    private static final String SEED_PATH = "app/src/main/assets/seed_places_surabaya.json";
    private static final String INPUT_TSV = "evals/synthetic_queries.tsv";
    private static final String OUTPUT_JSONL = "evals/santap_traces.jsonl";

    public static void main(String[] args) throws Exception {
        String inputTsvPath = (args.length > 0 && !args[0].trim().isEmpty()) ? args[0].trim() : INPUT_TSV;
        String outputJsonlPath = (args.length > 1 && !args[1].trim().isEmpty()) ? args[1].trim() : OUTPUT_JSONL;
        long paceMs = (args.length > 2 && !args[2].trim().isEmpty()) ? Long.parseLong(args[2].trim()) : 350L;

        Properties props = new Properties();
        try (FileInputStream fis = new FileInputStream("local.properties")) {
            props.load(fis);
        }
        String apiKey = props.getProperty("LLM_API_KEY", "").trim();
        String configuredModel = props.getProperty("LLM_MODEL", LlmApiService.DEFAULT_MODEL).trim();
        if (apiKey.isEmpty()) {
            throw new IllegalStateException("LLM_API_KEY is missing in local.properties");
        }

        LocalTrainedMoodModel mlModel;
        try (FileInputStream fis = new FileInputStream(MODEL_PATH)) {
            mlModel = LocalTrainedMoodModel.loadFromStream(fis);
        }
        List<Place> seedPlaces = loadSeedPlaces(SEED_PATH);

        LlmApiService llmService = new LlmApiService(apiKey, configuredModel, LlmApiService.DEFAULT_TIMEOUT_MS);
        OfflineMoodLexicon lexicon = new OfflineMoodLexicon();
        HybridMoodAnalyzer hybridAnalyzer = new HybridMoodAnalyzer(llmService, lexicon, mlModel);
        ContextFusionScorer scorer = new ContextFusionScorer();

        List<String> rows = Files.readAllLines(Paths.get(inputTsvPath), StandardCharsets.UTF_8);
        int total = 0;
        for (String r : rows) {
            if (r != null && !r.trim().isEmpty()) total++;
        }

        System.out.println("Starting SANTAP Live Trace Capture: " + total + " scenarios | paceMs=" + paceMs
                + " | POIs=" + seedPlaces.size() + " | ML=" + mlModel.getModelVersion() + " | ConfiguredModel=" + configuredModel);

        String systemPrompt = LlmRequestResponse.buildInteractiveSystemPrompt();
        int idx = 0;
        int liveOk = 0;
        int fallbackCount = 0;

        try (BufferedWriter writer = Files.newBufferedWriter(Paths.get(outputJsonlPath), StandardCharsets.UTF_8)) {
            for (String line : rows) {
                if (line == null || line.trim().isEmpty()) continue;
                idx++;
                String[] c = line.split("\t", -1);
                String id = c[0];
                String queryStyle = c[1];
                String emotionalNeed = c[2];
                String sensorContext = c[3];
                String selectedEmoji = c[4];
                String rawText = c[5];
                String initialFoodPref = c[6];
                double userLat = Double.parseDouble(c[7]);
                double userLon = Double.parseDouble(c[8]);
                float weatherTempC = Float.parseFloat(c[9]);
                boolean isRaining = Boolean.parseBoolean(c[10]);
                boolean isDay = Boolean.parseBoolean(c[11]);
                float ambientLux = Float.parseFloat(c[12]);
                String tasteSummary = c[13];
                String histRaw = c[14];
                String explicitFoodTemp = c[15];
                boolean tightBudget = Boolean.parseBoolean(c[16]);

                List<String> history = new ArrayList<>();
                if (!histRaw.trim().isEmpty()) {
                    for (String turn : histRaw.split(" \\|\\| ")) {
                        if (!turn.trim().isEmpty()) {
                            history.add(turn.trim());
                        }
                    }
                }

                MoodAnalysisInput input = new MoodAnalysisInput();
                input.selectedEmoji = selectedEmoji;
                input.rawText = rawText;
                input.initialFoodPref = initialFoodPref;
                input.userLat = userLat;
                input.userLon = userLon;
                input.weatherTempC = weatherTempC;
                input.isRaining = isRaining;
                input.isDay = isDay;
                input.ambientLux = ambientLux;

                // 1. Raw Local ML Prediction (diagnostic visibility)
                LocalTrainedMoodModel.Prediction rawMl = input.hasFreeText()
                        ? mlModel.predict(input.rawText)
                        : null;

                // 2. Hybrid Intent Analysis (Tier 0 / 1 / 2 / 3)
                long tIntent0 = System.nanoTime();
                ParsedMoodIntent intent = hybridAnalyzer.analyze(input, true);
                long intentLatencyMs = (System.nanoTime() - tIntent0) / 1_000_000L;

                // 3. ContextFusionScorer (40/25/15/20 + ReasonBuilder baseline)
                long tScore0 = System.nanoTime();
                List<ScoredPlace> scored = scorer.scoreAll(seedPlaces, input, intent);
                long scoreLatencyMs = (System.nanoTime() - tScore0) / 1_000_000L;

                List<ScoredPlace> top6 = new ArrayList<>(scored.subList(0, Math.min(6, scored.size())));

                // Exact prompt sent to Gemini Interactive stage
                String userPromptSent = LlmRequestResponse.buildInteractiveUserPrompt(
                        input, intent, top6, history, tasteSummary);

                // 4. Live Gemini Interactive Recommendation
                long tGem0 = System.nanoTime();
                LlmRequestResponse.InteractiveAiResponse interactive = null;
                String errorMessage = "";
                try {
                    interactive = llmService.generateInteractiveRecommendation(
                            input, intent, top6, history, tasteSummary);
                } catch (Exception ex) {
                    errorMessage = ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName();
                    // Sanitize any accidental key echo from exception messages
                    if (!apiKey.isEmpty() && errorMessage.contains(apiKey)) {
                        errorMessage = errorMessage.replace(apiKey, "<REDACTED>");
                    }
                }
                long interactiveLatencyMs = (System.nanoTime() - tGem0) / 1_000_000L;

                boolean fromLive = interactive != null && interactive.fromLiveGemini && !interactive.assistantReply.isEmpty();
                if (fromLive) {
                    liveOk++;
                } else {
                    fallbackCount++;
                }

                // Serialize full trace JSON line
                String jsonLine = buildTraceJsonLine(
                        id, queryStyle, emotionalNeed, sensorContext, explicitFoodTemp, tightBudget,
                        input, tasteSummary, history,
                        rawMl, mlModel.getConfidenceThreshold(),
                        intent, intentLatencyMs, scoreLatencyMs,
                        top6, systemPrompt, userPromptSent,
                        interactive, fromLive, interactiveLatencyMs, errorMessage
                );
                writer.write(jsonLine);
                writer.newLine();
                writer.flush();

                System.out.printf(Locale.ROOT,
                        "[%02d/%02d] %s | style=%-26s | tier=%-16s | live=%-5s | intent=%4dms | gemini=%5dms | reasons=%d%n",
                        idx, total, id, queryStyle, intent.analysisSource,
                        fromLive, intentLatencyMs, interactiveLatencyMs,
                        interactive != null ? interactive.placeReasonsById.size() : 0);

                // Gentle pacing to respect Gemini free-tier RPM budget
                if (idx < total && paceMs > 0) {
                    Thread.sleep(paceMs);
                }
            }
        }

        System.out.println("\n=== TRACE CAPTURE COMPLETE ===");
        System.out.println("Total traces: " + idx + " | Live Gemini OK: " + liveOk + " | Offline Fallback: " + fallbackCount);
    }

    private static String buildTraceJsonLine(
            String id,
            String queryStyle,
            String emotionalNeed,
            String sensorContext,
            String explicitFoodTemp,
            boolean tightBudget,
            MoodAnalysisInput input,
            String tasteSummary,
            List<String> history,
            LocalTrainedMoodModel.Prediction rawMl,
            float mlThreshold,
            ParsedMoodIntent intent,
            long intentLatencyMs,
            long scoreLatencyMs,
            List<ScoredPlace> top6,
            String systemPrompt,
            String userPromptSent,
            LlmRequestResponse.InteractiveAiResponse interactive,
            boolean fromLive,
            long interactiveLatencyMs,
            String errorMessage
    ) {
        StringBuilder sb = new StringBuilder(4096);
        sb.append("{");
        appendStr(sb, "id", id); sb.append(",");
        appendStr(sb, "query_style", queryStyle); sb.append(",");
        appendStr(sb, "emotional_need", emotionalNeed); sb.append(",");
        appendStr(sb, "sensor_context", sensorContext); sb.append(",");
        appendStr(sb, "explicit_food_temp", explicitFoodTemp); sb.append(",");
        sb.append("\"tight_budget\":").append(tightBudget).append(",");

        // input
        sb.append("\"input\":{");
        appendStr(sb, "selected_emoji", input.selectedEmoji); sb.append(",");
        appendStr(sb, "raw_text", input.rawText); sb.append(",");
        appendStr(sb, "initial_food_pref", input.initialFoodPref); sb.append(",");
        sb.append("\"user_lat\":").append(String.format(Locale.ROOT, "%.5f", input.userLat)).append(",");
        sb.append("\"user_lon\":").append(String.format(Locale.ROOT, "%.5f", input.userLon)).append(",");
        sb.append("\"weather_temp_c\":").append(String.format(Locale.ROOT, "%.1f", input.weatherTempC)).append(",");
        sb.append("\"is_raining\":").append(input.isRaining).append(",");
        sb.append("\"is_day\":").append(input.isDay).append(",");
        sb.append("\"ambient_lux\":").append(String.format(Locale.ROOT, "%.1f", input.ambientLux)).append(",");
        appendStr(sb, "day_night_context", input.getDayNightContext()); sb.append(",");
        appendStr(sb, "light_context", input.getLightContext()); sb.append(",");
        appendStr(sb, "personal_taste_summary", tasteSummary); sb.append(",");
        sb.append("\"conversation_history\":[");
        for (int i = 0; i < history.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append("\"").append(LlmRequestResponse.escapeJson(history.get(i))).append("\"");
        }
        sb.append("]},");

        // local_ml_raw
        if (rawMl == null) {
            sb.append("\"local_ml_raw\":null,");
        } else {
            sb.append("\"local_ml_raw\":{");
            appendStr(sb, "emotion", rawMl.emotion); sb.append(",");
            sb.append("\"emotion_confidence\":").append(String.format(Locale.ROOT, "%.4f", rawMl.emotionConfidence)).append(",");
            appendStr(sb, "food_temp", rawMl.foodTemp); sb.append(",");
            appendStr(sb, "atmosphere", rawMl.atmosphere); sb.append(",");
            sb.append("\"is_hemat\":").append(rawMl.isHemat).append(",");
            sb.append("\"hemat_prob\":").append(String.format(Locale.ROOT, "%.4f", rawMl.hematProbability)).append(",");
            sb.append("\"matched_vocab_terms\":").append(rawMl.matchedVocabTerms).append(",");
            sb.append("\"threshold\":").append(String.format(Locale.ROOT, "%.2f", mlThreshold));
            sb.append("},");
        }

        // hybrid_intent
        sb.append("\"hybrid_intent\":{");
        appendStr(sb, "analysis_source", intent.analysisSource); sb.append(",");
        appendStr(sb, "detected_emotion", intent.detectedEmotion); sb.append(",");
        appendStr(sb, "preferred_food_temp", intent.preferredFoodTemp); sb.append(",");
        appendStr(sb, "preferred_atmosphere", intent.preferredAtmosphere); sb.append(",");
        sb.append("\"max_price_tier\":").append(intent.maxPriceTier).append(",");
        sb.append("\"confidence\":").append(String.format(Locale.ROOT, "%.4f", intent.confidence)).append(",");
        appendStr(sb, "reason_hint", intent.reasonHint); sb.append(",");
        sb.append("\"extra_keywords\":[");
        List<String> kws = intent.extraKeywords != null ? intent.extraKeywords : Collections.emptyList();
        for (int i = 0; i < kws.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append("\"").append(LlmRequestResponse.escapeJson(kws.get(i))).append("\"");
        }
        sb.append("],\"latency_ms\":").append(intentLatencyMs);
        sb.append(",\"score_latency_ms\":").append(scoreLatencyMs).append("},");

        // top_6_places
        Map<Integer, String> reasonsMap = interactive != null ? interactive.placeReasonsById : Collections.emptyMap();
        sb.append("\"top_6_places\":[");
        for (int i = 0; i < top6.size(); i++) {
            if (i > 0) sb.append(",");
            ScoredPlace sp = top6.get(i);
            Place p = sp.place;
            String geminiReason = reasonsMap.getOrDefault(p.id, "");
            String finalReason = !geminiReason.isEmpty() ? geminiReason : sp.aiReason;
            sb.append("{");
            sb.append("\"rank\":").append(i + 1).append(",");
            sb.append("\"id\":").append(p.id).append(",");
            appendStr(sb, "name", p.name); sb.append(",");
            appendStr(sb, "category", p.category); sb.append(",");
            sb.append("\"price_tier\":").append(p.priceTier).append(",");
            appendStr(sb, "food_temp", p.foodTemp); sb.append(",");
            sb.append("\"is_indoor\":").append(p.isIndoor).append(",");
            sb.append("\"has_ac\":").append(p.hasAc).append(",");
            sb.append("\"distance_meters\":").append(Math.round(sp.distanceMeters)).append(",");
            sb.append("\"total_score\":").append(String.format(Locale.ROOT, "%.1f", sp.totalScore)).append(",");
            sb.append("\"mood_score\":").append(String.format(Locale.ROOT, "%.1f", sp.moodScore)).append(",");
            sb.append("\"weather_score\":").append(String.format(Locale.ROOT, "%.1f", sp.weatherScore)).append(",");
            sb.append("\"day_night_score\":").append(String.format(Locale.ROOT, "%.1f", sp.dayNightScore)).append(",");
            sb.append("\"distance_score\":").append(String.format(Locale.ROOT, "%.1f", sp.distanceScore)).append(",");
            appendStr(sb, "pin_color", sp.pinColor.name()); sb.append(",");
            appendStr(sb, "baseline_reason", sp.aiReason); sb.append(",");
            appendStr(sb, "gemini_reason", geminiReason); sb.append(",");
            appendStr(sb, "final_reason", finalReason);
            sb.append("}");
        }
        sb.append("],");

        // gemini_interactive
        sb.append("\"gemini_interactive\":{");
        appendStr(sb, "system_prompt", systemPrompt); sb.append(",");
        appendStr(sb, "user_prompt_sent", userPromptSent); sb.append(",");
        sb.append("\"from_live_gemini\":").append(fromLive).append(",");
        sb.append("\"latency_ms\":").append(interactiveLatencyMs).append(",");
        appendStr(sb, "error_message", errorMessage); sb.append(",");
        appendStr(sb, "assistant_reply", interactive != null ? interactive.assistantReply : ""); sb.append(",");
        sb.append("\"place_reasons_by_id\":{");
        boolean firstR = true;
        for (Map.Entry<Integer, String> e : reasonsMap.entrySet()) {
            if (!firstR) sb.append(",");
            firstR = false;
            sb.append("\"").append(e.getKey()).append("\":\"")
                    .append(LlmRequestResponse.escapeJson(e.getValue())).append("\"");
        }
        sb.append("},\"follow_ups\":[");
        List<String> fups = interactive != null ? interactive.followUpPrompts : Collections.emptyList();
        for (int i = 0; i < fups.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append("\"").append(LlmRequestResponse.escapeJson(fups.get(i))).append("\"");
        }
        sb.append("]}");

        sb.append("}");
        return sb.toString();
    }

    private static void appendStr(StringBuilder sb, String key, String value) {
        sb.append("\"").append(key).append("\":\"")
                .append(LlmRequestResponse.escapeJson(value != null ? value : "")).append("\"");
    }

    private static List<Place> loadSeedPlaces(String filePath) throws IOException {
        String json = new String(Files.readAllBytes(Paths.get(filePath)), StandardCharsets.UTF_8);
        List<Place> places = new ArrayList<>();
        Matcher objMatcher = Pattern.compile("\\{([^{}]+)\\}").matcher(json);
        while (objMatcher.find()) {
            String block = objMatcher.group(1);
            Place p = new Place();
            p.id = extractInt(block, "id");
            p.name = extractString(block, "name");
            p.category = extractString(block, "category");
            p.latitude = extractDouble(block, "latitude");
            p.longitude = extractDouble(block, "longitude");
            p.address = extractString(block, "address");
            p.priceTier = extractInt(block, "price_tier");
            p.isIndoor = extractBoolean(block, "is_indoor");
            p.hasAc = extractBoolean(block, "has_ac");
            p.foodTemp = extractString(block, "food_temp");
            p.moodTags = extractString(block, "mood_tags");
            p.weatherTags = extractString(block, "weather_tags");
            p.lightPref = extractString(block, "light_pref");
            p.userVibeTags = extractString(block, "user_vibe_tags");
            p.baseRating = (float) extractDouble(block, "base_rating");
            places.add(p);
        }
        return places;
    }

    private static String extractString(String block, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*\"([^\"]*)\"").matcher(block);
        return m.find() ? m.group(1) : "";
    }

    private static int extractInt(String block, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*(-?\\d+)").matcher(block);
        return m.find() ? Integer.parseInt(m.group(1)) : 0;
    }

    private static double extractDouble(String block, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?)").matcher(block);
        return m.find() ? Double.parseDouble(m.group(1)) : 0.0;
    }

    private static boolean extractBoolean(String block, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*(true|false)").matcher(block);
        return m.find() && Boolean.parseBoolean(m.group(1));
    }
}
