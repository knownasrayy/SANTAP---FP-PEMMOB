package com.santap.app.data.remote;

import com.santap.app.ai.model.MoodAnalysisInput;
import com.santap.app.ai.model.ParsedMoodIntent;
import com.santap.app.ai.model.ScoredPlace;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Klien HTTP Java 11 / Android (HttpURLConnection) untuk memanggil Gemini / Vertex AI Express API
 * dengan timeout ketat (<= 2.5 detik sesuai SSOT F-11) dan ekstraksi JSON terstruktur.
 */
public class LlmApiService {

    public static final int DEFAULT_TIMEOUT_MS = 2500;
    public static final int INTERACTIVE_TIMEOUT_MS = 9000;
    public static final String DEFAULT_MODEL = "gemini-flash-lite-latest";
    public static final String FALLBACK_MODEL = "gemini-3.5-flash";
    private static final String SECONDARY_FALLBACK_MODEL = "gemini-3.5-flash-lite";
    private static final int FALLBACK_TIMEOUT_MS = 1800;
    private static final int INTERACTIVE_CONNECT_TIMEOUT_MS = 2500;
    private static final int INTERACTIVE_FALLBACK_TIMEOUT_MS = 7500;
    private static final long INTERACTIVE_TOTAL_DEADLINE_MS = 14000L;

    private static final String VERTEX_EXPRESS_BASE =
            "https://aiplatform.googleapis.com/v1/publishers/google/models/";
    private static final String GEMINI_STUDIO_BASE =
            "https://generativelanguage.googleapis.com/v1beta/models/";

    private static final Set<String> VALID_EMOTIONS = new HashSet<>(Arrays.asList(
            "stres", "lelah", "senang", "hemat", "lapar", "santai"));
    private static final Set<String> VALID_FOOD_TEMPS = new HashSet<>(Arrays.asList(
            "hot_soup", "warm", "cold_fresh", "neutral"));
    private static final Set<String> VALID_ATMOSPHERES = new HashSet<>(Arrays.asList(
            "indoor_cozy", "indoor_ac", "any"));

    private final String apiKey;
    private final String model;
    private final int timeoutMs;

    public LlmApiService(String apiKey) {
        this(apiKey, DEFAULT_MODEL, DEFAULT_TIMEOUT_MS);
    }

    public LlmApiService(String apiKey, String model, int timeoutMs) {
        this.apiKey = apiKey != null ? apiKey.trim() : "";
        this.model = (model != null && !model.trim().isEmpty()) ? model.trim() : DEFAULT_MODEL;
        this.timeoutMs = timeoutMs > 0 ? timeoutMs : DEFAULT_TIMEOUT_MS;
    }

    public boolean isConfigured() {
        return !apiKey.isEmpty();
    }

    /**
     * Memanggil LLM API secara sinkron (wajib dijalankan di background thread / ExecutorService).
     *
     * @throws IOException jika koneksi gagal, timeout, HTTP != 200, atau JSON tidak valid.
     */
    public LlmRequestResponse.MoodLlmResult analyzeFreeText(MoodAnalysisInput input) throws IOException {
        if (!isConfigured()) {
            throw new IOException("LLM API key belum dikonfigurasi");
        }
        String requestBody = LlmRequestResponse.buildGenerateContentJson(input);
        String rawResponse = executePostWithFallback(requestBody, timeoutMs, Math.min(timeoutMs, FALLBACK_TIMEOUT_MS));
        return parseResponseJson(rawResponse);
    }

    /**
     * Memanggil Gemini API untuk menghasilkan balasan obrolan interaktif, alasan unik per tempat
     * makan (anti-template), dan 3 opsi lanjutan obrolan secara real-time.
     */
    public LlmRequestResponse.InteractiveAiResponse generateInteractiveRecommendation(
            MoodAnalysisInput input,
            ParsedMoodIntent intent,
            List<ScoredPlace> topPlaces,
            List<String> conversationHistory
    ) throws IOException {
        return generateInteractiveRecommendation(input, intent, topPlaces, conversationHistory, "");
    }

    /**
     * Memanggil Gemini API dengan opsi profil selera pengguna untuk personalisasi alasan & balasan.
     */
    public LlmRequestResponse.InteractiveAiResponse generateInteractiveRecommendation(
            MoodAnalysisInput input,
            ParsedMoodIntent intent,
            List<ScoredPlace> topPlaces,
            List<String> conversationHistory,
            String personalTasteSummary
    ) throws IOException {
        if (!isConfigured()) {
            throw new IOException("LLM API key belum dikonfigurasi");
        }
        String bodyWithMinimalThinking = LlmRequestResponse.buildInteractiveGenerateJson(
                input, intent, topPlaces, conversationHistory, true, personalTasteSummary);
        String bodyStandard = LlmRequestResponse.buildInteractiveGenerateJson(
                input, intent, topPlaces, conversationHistory, false, personalTasteSummary);
        // Utamakan gemini-3.5-flash (paling cepat ~2.4s & stabil untuk JSON interaktif),
        // lalu fallback ke model config & flash-lite
        String[] modelChain = DEFAULT_MODEL.equals(model)
                ? new String[]{FALLBACK_MODEL, DEFAULT_MODEL, SECONDARY_FALLBACK_MODEL}
                : new String[]{model, FALLBACK_MODEL, SECONDARY_FALLBACK_MODEL};
        int primaryReadTimeout = Math.max(timeoutMs, INTERACTIVE_TIMEOUT_MS);
        long deadlineMs = System.currentTimeMillis() + INTERACTIVE_TOTAL_DEADLINE_MS;
        IOException lastError = null;
        for (int i = 0; i < modelChain.length; i++) {
            String candidateModel = modelChain[i];
            if (candidateModel == null || candidateModel.trim().isEmpty()) continue;
            long remainingMs = deadlineMs - System.currentTimeMillis();
            if (i > 0 && remainingMs < 2500L) {
                break;
            }
            boolean supportsThinkingLevel = candidateModel.contains("gemini-3");
            String payload = supportsThinkingLevel ? bodyWithMinimalThinking : bodyStandard;
            int targetReadTimeout = (i == 0) ? primaryReadTimeout : INTERACTIVE_FALLBACK_TIMEOUT_MS;
            int currentReadTimeout = (int) Math.max(2500L, Math.min(targetReadTimeout, remainingMs));
            String endpoint = GEMINI_STUDIO_BASE + candidateModel + ":generateContent?key=" + apiKey;
            try {
                String rawResponse = executePostRaw(endpoint, payload, INTERACTIVE_CONNECT_TIMEOUT_MS, currentReadTimeout);
                return parseInteractiveResponseJson(rawResponse, topPlaces);
            } catch (IOException err) {
                lastError = err;
                String msg = err.getMessage();
                long retryRemainingMs = deadlineMs - System.currentTimeMillis();
                if (supportsThinkingLevel && msg != null && msg.contains("HTTP 400") && retryRemainingMs >= 2500L) {
                    try {
                        int retryRead = (int) Math.min(currentReadTimeout, retryRemainingMs);
                        String rawRetry = executePostRaw(endpoint, bodyStandard, INTERACTIVE_CONNECT_TIMEOUT_MS, retryRead);
                        return parseInteractiveResponseJson(rawRetry, topPlaces);
                    } catch (IOException retryErr) {
                        lastError = retryErr;
                    }
                }
            }
        }
        throw lastError != null ? lastError : new IOException("Semua model Gemini gagal merespons");
    }

    private String executePostWithFallback(
            String requestBody,
            int primaryTimeoutMs,
            int fallbackTimeoutMs
    ) throws IOException {
        String[] modelChain = FALLBACK_MODEL.equals(model)
                ? new String[]{model, SECONDARY_FALLBACK_MODEL}
                : new String[]{model, FALLBACK_MODEL};
        return executePostModelChain(requestBody, modelChain, primaryTimeoutMs, fallbackTimeoutMs);
    }

    private String executePostModelChain(
            String requestBody,
            String[] modelChain,
            int primaryTimeoutMs,
            int fallbackTimeoutMs
    ) throws IOException {
        IOException lastError = null;
        for (int i = 0; i < modelChain.length; i++) {
            String candidateModel = modelChain[i];
            if (candidateModel == null || candidateModel.trim().isEmpty()) {
                continue;
            }
            int currentTimeout = (i == 0) ? primaryTimeoutMs : fallbackTimeoutMs;
            String endpoint = GEMINI_STUDIO_BASE + candidateModel + ":generateContent?key=" + apiKey;
            try {
                return executePostRaw(endpoint, requestBody, currentTimeout);
            } catch (IOException err) {
                lastError = err;
                String msg = err.getMessage();
                if (apiKey.startsWith("AQ.") && msg != null
                        && (msg.contains("HTTP 401") || msg.contains("HTTP 403"))) {
                    String secondaryEndpoint = VERTEX_EXPRESS_BASE + candidateModel + ":generateContent?key=" + apiKey;
                    return executePostRaw(secondaryEndpoint, requestBody, currentTimeout);
                }
                boolean retryable = msg == null
                        || msg.contains("HTTP 503")
                        || msg.contains("HTTP 404")
                        || msg.contains("HTTP 429")
                        || msg.contains("HTTP 500")
                        || msg.toLowerCase(Locale.ROOT).contains("timed out")
                        || msg.toLowerCase(Locale.ROOT).contains("timeout");
                if (!retryable) {
                    throw err;
                }
            }
        }
        throw lastError != null ? lastError : new IOException("Semua model Gemini gagal merespons");
    }

    private String executePostRaw(String endpoint, String requestBody, int requestTimeoutMs) throws IOException {
        int connectTimeoutMs = Math.min(2000, Math.max(400, requestTimeoutMs / 3));
        int readTimeoutMs = Math.max(600, requestTimeoutMs - connectTimeoutMs);
        return executePostRaw(endpoint, requestBody, connectTimeoutMs, readTimeoutMs);
    }

    private String executePostRaw(
            String endpoint,
            String requestBody,
            int connectTimeoutMs,
            int readTimeoutMs
    ) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(endpoint).openConnection();
        try {
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(Math.max(400, connectTimeoutMs));
            conn.setReadTimeout(Math.max(600, readTimeoutMs));
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");

            byte[] payload = requestBody.getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(payload);
            }

            int status = conn.getResponseCode();
            InputStream stream = (status >= 200 && status < 300)
                    ? conn.getInputStream()
                    : conn.getErrorStream();
            String responseBody = readStream(stream);

            if (status < 200 || status >= 300) {
                throw new IOException("LLM HTTP " + status + ": " + truncate(responseBody, 350));
            }

            return responseBody;
        } finally {
            conn.disconnect();
        }
    }

    String buildEndpointUrl() {
        return GEMINI_STUDIO_BASE + model + ":generateContent?key=" + apiKey;
    }

    /**
     * Mengekstrak field JSON hasil LLM dari envelope response Gemini/Vertex AI.
     */
    public static LlmRequestResponse.MoodLlmResult parseResponseJson(String rawResponse) throws IOException {
        if (rawResponse == null || rawResponse.trim().isEmpty()) {
            throw new IOException("Response LLM kosong");
        }

        // Ambil teks di dalam "text": "..." lalu unescape
        String innerText = extractJsonStringValue(rawResponse, "text");
        String targetJson = (innerText != null && !innerText.isEmpty()) ? unescapeJson(innerText) : rawResponse;

        String emotion = normalizeChoice(extractJsonStringValue(targetJson, "emotion"), VALID_EMOTIONS, null);
        String foodTemp = normalizeChoice(extractJsonStringValue(targetJson, "food_temp"), VALID_FOOD_TEMPS, "neutral");
        String atmosphere = normalizeChoice(extractJsonStringValue(targetJson, "atmosphere"), VALID_ATMOSPHERES, "any");
        int maxPrice = extractJsonIntValue(targetJson, "max_price", 3);
        String reasonHint = extractJsonStringValue(targetJson, "reason_hint");

        if (emotion == null) {
            throw new IOException("JSON LLM tidak memuat field emotion valid");
        }

        return new LlmRequestResponse.MoodLlmResult(
                emotion,
                foodTemp,
                atmosphere,
                Math.max(1, Math.min(3, maxPrice)),
                reasonHint != null ? reasonHint : ""
        );
    }

    /**
     * Mengekstrak balasan percakapan, alasan unik per tempat, dan opsi follow-up dari JSON Gemini.
     */
    public static LlmRequestResponse.InteractiveAiResponse parseInteractiveResponseJson(String rawResponse)
            throws IOException {
        return parseInteractiveResponseJson(rawResponse, null);
    }

    /**
     * Mengekstrak JSON interaktif Gemini sekaligus memvalidasi grounding ID terhadap daftar kandidat
     * Top-6 agar ID halusinasi dibuang dan salah ketik 1 digit pada urutan yang tepat tetap terselamatkan.
     */
    public static LlmRequestResponse.InteractiveAiResponse parseInteractiveResponseJson(
            String rawResponse,
            List<ScoredPlace> candidatePlaces
    ) throws IOException {
        if (rawResponse == null || rawResponse.trim().isEmpty()) {
            throw new IOException("Response interaktif LLM kosong");
        }

        String targetJson = extractBestInteractivePayload(rawResponse);
        targetJson = stripMarkdownCodeFence(targetJson);

        String assistantReply = extractJsonStringValue(targetJson, "assistant_reply");
        if (assistantReply != null) {
            assistantReply = sanitizeDisplayText(unescapeJson(assistantReply));
        }

        List<Integer> parsedIds = new ArrayList<>();
        List<String> parsedReasons = new ArrayList<>();
        String placeArrayBody = extractJsonArrayBody(targetJson, "place_reasons");
        if (placeArrayBody != null && !placeArrayBody.isEmpty()) {
            Pattern objPattern = Pattern.compile("\\{[^{}]*\\}");
            Matcher objMatcher = objPattern.matcher(placeArrayBody);
            while (objMatcher.find()) {
                String obj = objMatcher.group();
                int id = extractJsonIntValue(obj, "id", -1);
                if (id <= 0) {
                    id = extractJsonIntValue(obj, "place_id", -1);
                }
                String reason = extractJsonStringValue(obj, "reason");
                if (id > 0 && reason != null && !reason.trim().isEmpty()) {
                    parsedIds.add(id);
                    parsedReasons.add(sanitizeDisplayText(unescapeJson(reason)));
                }
            }
        } else {
            // Fallback bila model mengembalikan place_reasons sebagai object map {"1":"...","2":"..."}
            String placeObjBody = extractJsonObjectBody(targetJson, "place_reasons");
            if (placeObjBody != null && !placeObjBody.isEmpty()) {
                Pattern pairPattern = Pattern.compile("\"(\\d+)\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");
                Matcher pairMatcher = pairPattern.matcher(placeObjBody);
                while (pairMatcher.find()) {
                    try {
                        int id = Integer.parseInt(pairMatcher.group(1));
                        String reason = sanitizeDisplayText(unescapeJson(pairMatcher.group(2)));
                        if (id > 0 && !reason.isEmpty()) {
                            parsedIds.add(id);
                            parsedReasons.add(reason);
                        }
                    } catch (NumberFormatException ignored) {
                        // Abaikan kunci non-integer
                    }
                }
            }
        }

        Map<Integer, String> placeReasons = new LinkedHashMap<>();
        if (candidatePlaces == null || candidatePlaces.isEmpty()) {
            for (int i = 0; i < parsedIds.size(); i++) {
                placeReasons.put(parsedIds.get(i), parsedReasons.get(i));
            }
        } else {
            int limit = Math.min(6, candidatePlaces.size());
            List<Integer> expectedIds = new ArrayList<>(limit);
            Set<Integer> allowedIds = new HashSet<>();
            for (int i = 0; i < limit; i++) {
                ScoredPlace sp = candidatePlaces.get(i);
                if (sp != null && sp.place != null) {
                    expectedIds.add(sp.place.id);
                    allowedIds.add(sp.place.id);
                }
            }
            // Pass 1: simpan semua ID yang persis ada dalam kandidat
            for (int i = 0; i < parsedIds.size(); i++) {
                int id = parsedIds.get(i);
                if (allowedIds.contains(id)) {
                    placeReasons.put(id, parsedReasons.get(i));
                }
            }
            // Pass 2: bila jumlah item cocok tepat dengan jumlah kandidat, selamatkan salah ketik 1 digit berdasarkan urutan
            if (parsedIds.size() == expectedIds.size()) {
                for (int i = 0; i < parsedIds.size(); i++) {
                    int id = parsedIds.get(i);
                    int expectedId = expectedIds.get(i);
                    if (!allowedIds.contains(id) && !placeReasons.containsKey(expectedId)) {
                        placeReasons.put(expectedId, parsedReasons.get(i));
                    }
                }
            }
        }

        List<String> followUps = new ArrayList<>();
        String followUpsBody = extractJsonArrayBody(targetJson, "follow_ups");
        if (followUpsBody != null && !followUpsBody.isEmpty()) {
            Pattern strPattern = Pattern.compile("\"((?:\\\\.|[^\"\\\\])*)\"");
            Matcher strMatcher = strPattern.matcher(followUpsBody);
            while (strMatcher.find() && followUps.size() < 3) {
                String item = sanitizeDisplayText(unescapeJson(strMatcher.group(1)));
                if (!item.isEmpty()) {
                    followUps.add(item);
                }
            }
        }

        if ((assistantReply == null || assistantReply.isEmpty()) && placeReasons.isEmpty()) {
            throw new IOException("JSON interaktif LLM tidak memuat assistant_reply maupun place_reasons");
        }

        return new LlmRequestResponse.InteractiveAiResponse(
                assistantReply != null ? assistantReply : "",
                placeReasons,
                followUps,
                true
        );
    }

    private static String extractBestInteractivePayload(String rawResponse) {
        Pattern p = Pattern.compile("\"text\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");
        Matcher m = p.matcher(rawResponse);
        String lastCandidate = null;
        while (m.find()) {
            String decoded = unescapeJson(m.group(1));
            lastCandidate = decoded;
            if (decoded.contains("\"assistant_reply\"") || decoded.contains("\"place_reasons\"")) {
                return decoded;
            }
        }
        return lastCandidate != null ? lastCandidate : rawResponse;
    }

    private static String stripMarkdownCodeFence(String text) {
        if (text == null) return "";
        String trimmed = text.trim();
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            if (firstNewline > 0) {
                trimmed = trimmed.substring(firstNewline + 1);
            }
            if (trimmed.endsWith("```")) {
                trimmed = trimmed.substring(0, trimmed.length() - 3);
            }
        }
        return trimmed.trim();
    }

    private static String extractJsonArrayBody(String json, String key) {
        if (json == null || key == null) return null;
        Pattern keyPat = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\\[");
        Matcher m = keyPat.matcher(json);
        if (!m.find()) return null;
        int start = m.end();
        int depth = 1;
        boolean inString = false;
        boolean escaped = false;
        for (int i = start; i < json.length(); i++) {
            char c = json.charAt(i);
            if (inString) {
                if (escaped) {
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if (c == '"') {
                    inString = false;
                }
            } else {
                if (c == '"') {
                    inString = true;
                } else if (c == '[') {
                    depth++;
                } else if (c == ']') {
                    depth--;
                    if (depth == 0) {
                        return json.substring(start, i);
                    }
                }
            }
        }
        return null;
    }

    private static String extractJsonObjectBody(String json, String key) {
        if (json == null || key == null) return null;
        Pattern keyPat = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\\{");
        Matcher m = keyPat.matcher(json);
        if (!m.find()) return null;
        int start = m.end();
        int depth = 1;
        boolean inString = false;
        boolean escaped = false;
        for (int i = start; i < json.length(); i++) {
            char c = json.charAt(i);
            if (inString) {
                if (escaped) {
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if (c == '"') {
                    inString = false;
                }
            } else {
                if (c == '"') {
                    inString = true;
                } else if (c == '{') {
                    depth++;
                } else if (c == '}') {
                    depth--;
                    if (depth == 0) {
                        return json.substring(start, i);
                    }
                }
            }
        }
        return null;
    }

    private static String sanitizeDisplayText(String text) {
        if (text == null) return "";
        return text.replace("\u2014", ", ").replace("\u2013", "-").trim();
    }

    private static String normalizeChoice(String value, Set<String> allowed, String defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        String lower = value.toLowerCase(Locale.ROOT).trim();
        return allowed.contains(lower) ? lower : defaultValue;
    }

    private static String extractJsonStringValue(String json, String key) {
        Pattern p = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");
        Matcher m = p.matcher(json);
        return m.find() ? m.group(1) : null;
    }

    private static int extractJsonIntValue(String json, String key, int defaultValue) {
        Pattern p = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\"?(\\d+)\"?");
        Matcher m = p.matcher(json);
        if (m.find()) {
            try {
                return Integer.parseInt(m.group(1));
            } catch (NumberFormatException ignored) {
                return defaultValue;
            }
        }
        return defaultValue;
    }

    private static String unescapeJson(String escaped) {
        if (escaped == null || escaped.indexOf('\\') < 0) {
            return escaped != null ? escaped : "";
        }
        StringBuilder sb = new StringBuilder(escaped.length());
        int len = escaped.length();
        for (int i = 0; i < len; i++) {
            char c = escaped.charAt(i);
            if (c == '\\' && i + 1 < len) {
                char next = escaped.charAt(++i);
                switch (next) {
                    case '"': sb.append('"'); break;
                    case '\\': sb.append('\\'); break;
                    case '/': sb.append('/'); break;
                    case 'n': sb.append('\n'); break;
                    case 'r': sb.append('\r'); break;
                    case 't': sb.append('\t'); break;
                    case 'b': sb.append('\b'); break;
                    case 'f': sb.append('\f'); break;
                    case 'u':
                        if (i + 4 < len) {
                            String hex = escaped.substring(i + 1, i + 5);
                            try {
                                sb.append((char) Integer.parseInt(hex, 16));
                                i += 4;
                            } catch (NumberFormatException ignored) {
                                sb.append("\\u");
                            }
                        } else {
                            sb.append("\\u");
                        }
                        break;
                    default:
                        sb.append(next);
                        break;
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String readStream(InputStream is) throws IOException {
        if (is == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
        }
        return sb.toString();
    }

    private static String truncate(String s, int maxLen) {
        if (s == null) {
            return "";
        }
        return s.length() <= maxLen ? s : s.substring(0, maxLen) + "...";
    }
}
