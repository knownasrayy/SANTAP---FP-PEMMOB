package com.santap.app.data.remote;

import com.santap.app.ai.model.MoodAnalysisInput;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Klien HTTP Java 11 / Android (HttpURLConnection) untuk memanggil Gemini / Vertex AI Express API
 * dengan timeout ketat (<= 2.5 detik sesuai SSOT F-11) dan ekstraksi JSON terstruktur.
 */
public class LlmApiService {

    public static final int DEFAULT_TIMEOUT_MS = 2500;
    public static final String DEFAULT_MODEL = "gemini-flash-lite-latest";
    public static final String FALLBACK_MODEL = "gemini-2.0-flash-lite";
    private static final int FALLBACK_TIMEOUT_MS = 1200;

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
        String primaryEndpoint = buildEndpointUrl();

        try {
            return executePost(primaryEndpoint, requestBody);
        } catch (IOException primaryError) {
            String msg = primaryError.getMessage();
            if (msg != null && (msg.contains("HTTP 503") || msg.contains("HTTP 404") || msg.contains("HTTP 429"))
                    && !FALLBACK_MODEL.equals(model)) {
                String fallbackModelUrl = GEMINI_STUDIO_BASE + FALLBACK_MODEL + ":generateContent?key=" + apiKey;
                return executePost(fallbackModelUrl, requestBody, Math.min(timeoutMs, FALLBACK_TIMEOUT_MS));
            }
            if (apiKey.startsWith("AQ.") && msg != null
                    && (msg.contains("HTTP 401") || msg.contains("HTTP 403"))) {
                String secondaryEndpoint = VERTEX_EXPRESS_BASE + model + ":generateContent?key=" + apiKey;
                return executePost(secondaryEndpoint, requestBody, timeoutMs);
            }
            throw primaryError;
        }
    }

    private LlmRequestResponse.MoodLlmResult executePost(String endpoint, String requestBody) throws IOException {
        return executePost(endpoint, requestBody, timeoutMs);
    }

    private LlmRequestResponse.MoodLlmResult executePost(String endpoint, String requestBody, int requestTimeoutMs) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(endpoint).openConnection();
        try {
            int connectTimeoutMs = Math.min(900, Math.max(400, requestTimeoutMs / 3));
            int readTimeoutMs = Math.max(600, requestTimeoutMs - connectTimeoutMs);
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(connectTimeoutMs);
            conn.setReadTimeout(readTimeoutMs);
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

            return parseResponseJson(responseBody);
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
        Pattern p = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*(\\d+)");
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
        return escaped
                .replace("\\\"", "\"")
                .replace("\\n", "\n")
                .replace("\\r", "\r")
                .replace("\\t", "\t")
                .replace("\\\\", "\\");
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
