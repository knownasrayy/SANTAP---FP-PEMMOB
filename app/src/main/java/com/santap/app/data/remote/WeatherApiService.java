package com.santap.app.data.remote;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Klien HTTP Java 11 / Android (HttpURLConnection) untuk mengambil data cuaca real-time
 * dari Open-Meteo Weather API (gratis, tanpa API key) sesuai SANTAP_SSOT.md.
 */
public class WeatherApiService {

    public static final int DEFAULT_TIMEOUT_MS = 4000;
    public static final String SOURCE_OPEN_METEO = "open_meteo";
    public static final String SOURCE_OFFLINE_CACHE = "offline_cache";
    public static final String SOURCE_OFFLINE_DEFAULT = "offline_default";

    private static final String OPEN_METEO_ENDPOINT =
            "https://api.open-meteo.com/v1/forecast?latitude=%.5f&longitude=%.5f"
                    + "&current=temperature_2m,relative_humidity_2m,rain,weather_code,is_day,precipitation,showers,cloud_cover"
                    + "&timezone=auto";

    /**
     * Snapshot data atmosfer terstruktur hasil parsing Open-Meteo atau cache lokal.
     */
    public static class WeatherSnapshot {
        public final float tempC;
        public final int humidityPercent;
        public final float rainMm;
        public final int weatherCode;
        public final boolean isRaining;
        public final boolean isDay;
        public final String conditionLabel;
        public final String source;
        public final long fetchedAtMs;

        public WeatherSnapshot(float tempC, int humidityPercent, float rainMm, int weatherCode,
                               boolean isRaining, boolean isDay, String conditionLabel,
                               String source, long fetchedAtMs) {
            this.tempC = tempC;
            this.humidityPercent = humidityPercent;
            this.rainMm = rainMm;
            this.weatherCode = weatherCode;
            this.isRaining = isRaining;
            this.isDay = isDay;
            this.conditionLabel = conditionLabel != null ? conditionLabel : "Berawan";
            this.source = source != null ? source : SOURCE_OPEN_METEO;
            this.fetchedAtMs = fetchedAtMs;
        }

        public String getSummaryText() {
            return Math.round(tempC) + "°C • " + conditionLabel;
        }

        public String getDayNightLabel() {
            return isDay ? "Siang" : "Malam";
        }
    }

    private final int timeoutMs;

    public WeatherApiService() {
        this(DEFAULT_TIMEOUT_MS);
    }

    public WeatherApiService(int timeoutMs) {
        this.timeoutMs = timeoutMs > 0 ? timeoutMs : DEFAULT_TIMEOUT_MS;
    }

    /**
     * Membentuk URL query Open-Meteo untuk koordinat GPS tertentu.
     */
    public static String buildEndpointUrl(double lat, double lon) {
        return String.format(Locale.US, OPEN_METEO_ENDPOINT, lat, lon);
    }

    /**
     * Mengambil cuaca terkini secara sinkron (wajib dijalankan di background thread / ExecutorService).
     *
     * @throws IOException jika jaringan gagal, timeout, HTTP != 200, atau payload tidak valid.
     */
    public WeatherSnapshot fetchCurrentWeather(double lat, double lon) throws IOException {
        String endpoint = buildEndpointUrl(lat, lon);
        HttpURLConnection conn = (HttpURLConnection) new URL(endpoint).openConnection();
        try {
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(timeoutMs);
            conn.setReadTimeout(timeoutMs);
            conn.setRequestProperty("User-Agent", "SANTAP-Android-App/1.0");

            int status = conn.getResponseCode();
            InputStream stream = (status >= 200 && status < 300)
                    ? conn.getInputStream()
                    : conn.getErrorStream();
            String body = readStream(stream);

            if (status < 200 || status >= 300) {
                throw new IOException("Open-Meteo HTTP " + status + ": " + truncate(body, 200));
            }
            return parseWeatherJson(body);
        } finally {
            conn.disconnect();
        }
    }

    /**
     * Mem-parsing JSON respons Open-Meteo (blok "current") menjadi WeatherSnapshot tanpa ketergantungan
     * stub org.json Android sehingga aman diuji di JVM unit test maupun perangkat fisik.
     */
    public static WeatherSnapshot parseWeatherJson(String rawJson) throws IOException {
        if (rawJson == null || rawJson.trim().isEmpty()) {
            throw new IOException("Respons Open-Meteo kosong");
        }

        String currentBlock = extractCurrentBlock(rawJson);
        if (currentBlock == null) {
            throw new IOException("Blok 'current' tidak ditemukan pada respons Open-Meteo");
        }

        Float tempC = extractNumber(currentBlock, "temperature_2m");
        if (tempC == null) {
            throw new IOException("Field 'temperature_2m' tidak ditemukan pada blok 'current'");
        }

        Float humidityVal = extractNumber(currentBlock, "relative_humidity_2m");
        Float rainVal = extractNumber(currentBlock, "rain");
        Float precipVal = extractNumber(currentBlock, "precipitation");
        Float showersVal = extractNumber(currentBlock, "showers");
        Float cloudCoverVal = extractNumber(currentBlock, "cloud_cover");
        Float codeVal = extractNumber(currentBlock, "weather_code");
        Float isDayVal = extractNumber(currentBlock, "is_day");

        int humidityPercent = humidityVal != null
                ? Math.max(0, Math.min(100, Math.round(humidityVal)))
                : 70;
        float rainMm = rainVal != null ? Math.max(0f, rainVal) : 0f;
        float precipMm = precipVal != null ? Math.max(0f, precipVal) : rainMm;
        float showersMm = showersVal != null ? Math.max(0f, showersVal) : 0f;
        float cloudCoverPercent = cloudCoverVal != null ? Math.max(0f, Math.min(100f, cloudCoverVal)) : -1f;
        boolean hasPrecipTelemetry = (rainVal != null || precipVal != null || showersVal != null);

        int rawWeatherCode = codeVal != null ? Math.round(codeVal) : 0;
        boolean isDay = isDayVal == null || Math.round(isDayVal) == 1;

        float measuredWaterMm = Math.max(rainMm, Math.max(precipMm, showersMm));
        int effectiveCode = resolveEffectiveWeatherCode(
                tempC, humidityPercent, rainMm, precipMm, showersMm, cloudCoverPercent,
                rawWeatherCode, hasPrecipTelemetry);
        boolean isRaining = isRainWeatherCode(effectiveCode)
                || (measuredWaterMm >= 0.25f && effectiveCode != 0 && effectiveCode != 1 && effectiveCode != 2 && effectiveCode != 3);
        String conditionLabel = mapWmoCodeToIndonesian(effectiveCode, measuredWaterMm);

        return new WeatherSnapshot(
                tempC,
                humidityPercent,
                measuredWaterMm,
                effectiveCode,
                isRaining,
                isDay,
                conditionLabel,
                SOURCE_OPEN_METEO,
                System.currentTimeMillis()
        );
    }

    /**
     * Memetakan kode cuaca WMO Open-Meteo menjadi label ringkas bahasa Indonesia.
     */
    public static String mapWmoCodeToIndonesian(int weatherCode, float rainMm) {
        if (weatherCode == 0) {
            return "Cerah";
        }
        if (weatherCode == 1 || weatherCode == 2) {
            return "Cerah Berawan";
        }
        if (weatherCode == 3) {
            return "Berawan";
        }
        if (weatherCode == 45 || weatherCode == 48) {
            return "Berkabut";
        }
        if (weatherCode == 51 || weatherCode == 53 || weatherCode == 55
                || weatherCode == 56 || weatherCode == 57) {
            return "Gerimis";
        }
        if (weatherCode == 61 || weatherCode == 66 || weatherCode == 80) {
            return "Hujan Ringan";
        }
        if (weatherCode == 63 || weatherCode == 81) {
            return "Hujan Sedang";
        }
        if (weatherCode == 65 || weatherCode == 67 || weatherCode == 82) {
            return "Hujan Lebat";
        }
        if ((weatherCode >= 71 && weatherCode <= 77) || weatherCode == 85 || weatherCode == 86) {
            return "Hujan Es/Salju";
        }
        if (weatherCode == 95 || weatherCode == 96 || weatherCode == 99) {
            return "Badai Petir";
        }
        return rainMm > 0.05f ? "Hujan Ringan" : "Berawan";
    }

    /**
     * Menyelaraskan kode WMO Open-Meteo agar noise model gerimis ringan (mis. weather_code=51
     * dengan rain=0.00 mm / precipitation=0.03 mm saat siang 31°C) tidak salah terbaca sebagai hujan.
     */
    public static int resolveEffectiveWeatherCode(
            float tempC,
            int humidityPercent,
            float rainMm,
            float precipMm,
            float showersMm,
            float cloudCoverPercent,
            int rawWeatherCode,
            boolean hasPrecipTelemetry
    ) {
        if (!hasPrecipTelemetry) {
            return rawWeatherCode;
        }
        float measuredWaterMm = Math.max(rainMm, Math.max(precipMm, showersMm));
        boolean isMildDrizzleOrShower = rawWeatherCode == 51 || rawWeatherCode == 53 || rawWeatherCode == 80;
        if (!isMildDrizzleOrShower) {
            return rawWeatherCode;
        }

        boolean isDryOrTraceOnly = (rainMm <= 0.05f && measuredWaterMm < 0.20f)
                || (rawWeatherCode == 51 && rainMm <= 0.05f && measuredWaterMm < 0.30f)
                || (tempC >= 30.0f && humidityPercent < 72 && measuredWaterMm < 0.40f)
                || (cloudCoverPercent >= 0f && cloudCoverPercent < 55f && measuredWaterMm < 0.50f);
        if (!isDryOrTraceOnly) {
            return rawWeatherCode;
        }

        if (cloudCoverPercent >= 70f) {
            return 3; // Berawan
        }
        if (cloudCoverPercent >= 25f) {
            return 2; // Cerah Berawan
        }
        if (cloudCoverPercent >= 0f) {
            return 0; // Cerah
        }
        return (tempC >= 29.0f && humidityPercent < 75) ? 2 : 3;
    }

    public static boolean isRainWeatherCode(int weatherCode) {
        return (weatherCode >= 51 && weatherCode <= 67)
                || (weatherCode >= 80 && weatherCode <= 82)
                || (weatherCode >= 95 && weatherCode <= 99);
    }

    private static String extractCurrentBlock(String json) {
        Pattern p = Pattern.compile("\"current\"\\s*:\\s*\\{([^}]*)\\}");
        Matcher m = p.matcher(json);
        return m.find() ? m.group(1) : null;
    }

    private static Float extractNumber(String jsonBlock, String key) {
        Pattern p = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?)");
        Matcher m = p.matcher(jsonBlock);
        if (!m.find()) {
            return null;
        }
        try {
            return Float.parseFloat(m.group(1));
        } catch (NumberFormatException ignored) {
            return null;
        }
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
