package com.santap.app.data.remote;

import com.santap.app.ai.model.MoodAnalysisInput;

import java.util.Locale;

/**
 * DTO & pembangun payload JSON murni Java 11 untuk Gemini API / Vertex AI Express Mode API.
 * Memastikan LLM mengembalikan JSON terstruktur sesuai kontrak SANTAP_SSOT v1.4.
 */
public class LlmRequestResponse {

    /**
     * Hasil ekstraksi JSON terstruktur dari respons LLM sebelum dikonversi ke ParsedMoodIntent.
     */
    public static class MoodLlmResult {
        public final String emotion;
        public final String foodTemp;
        public final String atmosphere;
        public final int maxPrice;
        public final String reasonHint;

        public MoodLlmResult(
                String emotion,
                String foodTemp,
                String atmosphere,
                int maxPrice,
                String reasonHint
        ) {
            this.emotion = emotion != null ? emotion : "santai";
            this.foodTemp = foodTemp != null ? foodTemp : "neutral";
            this.atmosphere = atmosphere != null ? atmosphere : "any";
            this.maxPrice = Math.max(1, Math.min(3, maxPrice));
            this.reasonHint = reasonHint != null ? reasonHint : "";
        }
    }

    /**
     * System prompt terkunci (mengacu IndoNLU EmoT & Kaggle Food choices) agar LLM membalas JSON murni.
     */
    public static String buildSystemPrompt() {
        return "Kamu adalah mesin analisis Mood-to-Food untuk aplikasi kuliner Indonesia SANTAP. "
                + "Ekstrak intensi perasaan dan kebutuhan makanan pengguna dari curhat Bahasa Indonesia "
                + "(termasuk bahasa gaul mahasiswa) bersama konteks cuaca dan siang/malam. "
                + "Balas HANYA 1 objek JSON valid tanpa teks lain dan tanpa markdown dengan skema:\n"
                + "{\"emotion\":\"stres|lelah|senang|hemat|lapar|santai\","
                + "\"food_temp\":\"hot_soup|warm|cold_fresh|neutral\","
                + "\"atmosphere\":\"indoor_cozy|indoor_ac|any\","
                + "\"max_price\":1,"
                + "\"reason_hint\":\"ringkasan singkat maks 15 kata\"}";
    }

    /**
     * Membangun payload JSON request untuk endpoint Gemini / Vertex AI generateContent.
     * Menetapkan thinkingBudget=0 agar latensi tetap cepat (<= 2.5 detik sesuai SSOT F-11).
     */
    public static String buildGenerateContentJson(MoodAnalysisInput input) {
        String userPrompt = buildUserPrompt(input);
        return "{"
                + "\"systemInstruction\":{\"parts\":[{\"text\":\"" + escapeJson(buildSystemPrompt()) + "\"}]},"
                + "\"contents\":[{\"role\":\"user\",\"parts\":[{\"text\":\"" + escapeJson(userPrompt) + "\"}]}],"
                + "\"generationConfig\":{"
                + "\"temperature\":0.2,"
                + "\"maxOutputTokens\":180,"
                + "\"responseMimeType\":\"application/json\""
                + "}"
                + "}";
    }

    public static String buildUserPrompt(MoodAnalysisInput input) {
        String rawText = input != null && input.rawText != null ? input.rawText.trim() : "";
        String emoji = input != null && input.selectedEmoji != null ? input.selectedEmoji.trim() : "";
        String initialPref = input != null && input.initialFoodPref != null ? input.initialFoodPref.trim() : "";
        float tempC = input != null ? input.weatherTempC : 29.0f;
        boolean raining = input != null && input.isRaining;
        String dayNight = input != null ? input.getDayNightContext() : "siang";
        String lightCtx = input != null ? input.getLightContext() : "terang";

        return String.format(
                Locale.ROOT,
                "Curhat pengguna: \"%s\" | Emoji: \"%s\" | Preferensi awal: \"%s\" | "
                        + "Konteks: suhu=%.1f C, hujan=%s, waktu=%s, cahaya=%s.",
                rawText,
                emoji,
                initialPref,
                tempC,
                raining ? "ya" : "tidak",
                dayNight,
                lightCtx
        );
    }

    public static String escapeJson(String input) {
        if (input == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(input.length() + 16);
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            switch (c) {
                case '\"':
                    sb.append("\\\"");
                    break;
                case '\\':
                    sb.append("\\\\");
                    break;
                case '\n':
                    sb.append("\\n");
                    break;
                case '\r':
                    sb.append("\\r");
                    break;
                case '\t':
                    sb.append("\\t");
                    break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                    break;
            }
        }
        return sb.toString();
    }
}
