package com.santap.app.data.remote;

import com.santap.app.ai.model.MoodAnalysisInput;
import com.santap.app.ai.model.ParsedMoodIntent;
import com.santap.app.ai.model.ScoredPlace;
import com.santap.app.data.model.Place;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * DTO & pembangun payload JSON murni Java 11 untuk Gemini API / Vertex AI Express Mode API.
 * Mendukung klasifikasi mood terstruktur serta generasi balasan & alasan kuliner interaktif per tempat.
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
     * Hasil generasi AI interaktif real-time dari Gemini untuk Top-N tempat makan:
     * - assistantReply: balasan hangat & personal menanggapi langsung mood/curhat & cuaca pengguna
     * - placeReasonsById: alasan unik buatan Gemini untuk setiap tempat makan (anti copy-paste)
     * - followUpPrompts: 3 saran lanjutan obrolan buatan Gemini yang bisa diklik pengguna
     */
    public static class InteractiveAiResponse {
        public final String assistantReply;
        public final Map<Integer, String> placeReasonsById;
        public final List<String> followUpPrompts;
        public final boolean fromLiveGemini;

        public InteractiveAiResponse(
                String assistantReply,
                Map<Integer, String> placeReasonsById,
                List<String> followUpPrompts,
                boolean fromLiveGemini
        ) {
            this.assistantReply = assistantReply != null ? assistantReply.trim() : "";
            this.placeReasonsById = placeReasonsById != null
                    ? Collections.unmodifiableMap(new LinkedHashMap<>(placeReasonsById))
                    : Collections.emptyMap();
            this.followUpPrompts = followUpPrompts != null
                    ? Collections.unmodifiableList(new ArrayList<>(followUpPrompts))
                    : Collections.emptyList();
            this.fromLiveGemini = fromLiveGemini;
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

    /**
     * System prompt untuk asisten kuliner generatif SANTAP agar benar-benar merespons secara
     * interaktif, spesifik ke tiap makanan, dan memberi saran lanjutan obrolan yang alami.
     */
    public static String buildInteractiveSystemPrompt() {
        return "Kamu adalah SANTAP AI, teman kuliner Surabaya yang hangat, ekspresif, dan interaktif. "
                + "Tanggapi langsung perasaan, curhatan, atau pilihan mood pengguna beserta cuaca Surabaya saat ini "
                + "dengan bahasa Indonesia yang natural dan santai (seperti teman yang tahu banyak tempat makan enak, bukan robot). "
                + "DILARANG keras mengulang pola kalimat pembuka yang sama untuk setiap tempat makan (misalnya dilarang menulis 'Cocok untuk suasana hati...' berulang-ulang). "
                + "Setiap tempat WAJIB punya alasan unik yang menyebut karakter hidangan atau suasana khas tempat itu serta hubungannya dengan perasaan & cuaca pengguna. "
                + "Gunakan HANYA id tempat dari daftar kandidat yang diberikan (jangan mengarang tempat atau id baru). "
                + "Array place_reasons WAJIB memuat SEMUA id kandidat yang diberikan secara lengkap (jika ada 6 kandidat, wajib tepat 6 objek sesuai id angkanya, tidak boleh kurang). "
                + "Array follow_ups WAJIB memuat tepat 3 opsi lanjutan singkat, masing-masing 2 sampai 5 kata saja. "
                + "Jangan gunakan tanda em dash. "
                + "Balas HANYA 1 objek JSON valid tanpa markdown dengan skema persis:\n"
                + "{\"assistant_reply\":\"balasan obrolan hangat 1-2 kalimat maks 38 kata\","
                + "\"place_reasons\":[{\"id\":1,\"reason\":\"alasan unik 1 kalimat maks 24 kata\"}],"
                + "\"follow_ups\":[\"opsi singkat 2-5 kata\",\"opsi kedua singkat\",\"opsi ketiga singkat\"]}";
    }

    /**
     * Membangun payload JSON request untuk generasi respon interaktif Top-N tempat via Gemini.
     */
    public static String buildInteractiveGenerateJson(
            MoodAnalysisInput input,
            ParsedMoodIntent intent,
            List<ScoredPlace> topPlaces,
            List<String> conversationHistory
    ) {
        return buildInteractiveGenerateJson(input, intent, topPlaces, conversationHistory, false);
    }

    public static String buildInteractiveGenerateJson(
            MoodAnalysisInput input,
            ParsedMoodIntent intent,
            List<ScoredPlace> topPlaces,
            List<String> conversationHistory,
            boolean useMinimalThinking
    ) {
        return buildInteractiveGenerateJson(input, intent, topPlaces, conversationHistory, useMinimalThinking, "");
    }

    public static String buildInteractiveGenerateJson(
            MoodAnalysisInput input,
            ParsedMoodIntent intent,
            List<ScoredPlace> topPlaces,
            List<String> conversationHistory,
            boolean useMinimalThinking,
            String personalTasteSummary
    ) {
        String userPrompt = buildInteractiveUserPrompt(input, intent, topPlaces, conversationHistory, personalTasteSummary);
        String thinkingField = useMinimalThinking
                ? ",\"thinkingConfig\":{\"thinkingLevel\":\"MINIMAL\"}"
                : "";
        return "{"
                + "\"systemInstruction\":{\"parts\":[{\"text\":\"" + escapeJson(buildInteractiveSystemPrompt()) + "\"}]},"
                + "\"contents\":[{\"role\":\"user\",\"parts\":[{\"text\":\"" + escapeJson(userPrompt) + "\"}]}],"
                + "\"generationConfig\":{"
                + "\"temperature\":0.8,"
                + "\"maxOutputTokens\":2048,"
                + "\"responseMimeType\":\"application/json\""
                + thinkingField
                + "}"
                + "}";
    }

    public static String buildInteractiveUserPrompt(
            MoodAnalysisInput input,
            ParsedMoodIntent intent,
            List<ScoredPlace> topPlaces,
            List<String> conversationHistory
    ) {
        return buildInteractiveUserPrompt(input, intent, topPlaces, conversationHistory, "");
    }

    public static String buildInteractiveUserPrompt(
            MoodAnalysisInput input,
            ParsedMoodIntent intent,
            List<ScoredPlace> topPlaces,
            List<String> conversationHistory,
            String personalTasteSummary
    ) {
        StringBuilder sb = new StringBuilder();
        String rawText = input != null && input.rawText != null ? input.rawText.trim() : "";
        String emoji = input != null && input.selectedEmoji != null ? input.selectedEmoji.trim() : "";
        String detected = intent != null && intent.detectedEmotion != null ? intent.detectedEmotion : "santai";
        float tempC = input != null ? input.weatherTempC : 29.0f;
        boolean raining = input != null && input.isRaining;
        String dayNight = input != null ? input.getDayNightContext() : "siang";
        String lightCtx = input != null ? input.getLightContext() : "terang";

        if (personalTasteSummary != null && !personalTasteSummary.trim().isEmpty()) {
            sb.append("Profil selera favorit pengguna dari riwayat sebelumnya: ")
                    .append(personalTasteSummary.trim())
                    .append("\n");
        }

        if (conversationHistory != null && !conversationHistory.isEmpty()) {
            sb.append("Riwayat obrolan sebelumnya:\n");
            int start = Math.max(0, conversationHistory.size() - 4);
            for (int i = start; i < conversationHistory.size(); i++) {
                sb.append("- ").append(conversationHistory.get(i)).append("\n");
            }
        }

        sb.append("Input pengguna sekarang: ");
        if (!rawText.isEmpty()) {
            sb.append("\"").append(rawText).append("\" (mood terdeteksi: ").append(detected).append(")");
        } else {
            sb.append("memilih mood ").append(emoji.isEmpty() ? detected : emoji);
        }
        sb.append("\n");

        sb.append(String.format(
                Locale.ROOT,
                "Konteks Surabaya sekarang: suhu %.0f C, hujan=%s, waktu=%s, pencahayaan=%s.\n",
                tempC,
                raining ? "ya (sedang gerimis/hujan)" : "tidak",
                dayNight,
                lightCtx
        ));

        int limit = topPlaces != null ? Math.min(6, topPlaces.size()) : 0;
        sb.append("Kandidat tempat makan terbaik (WAJIB tulis tepat ")
                .append(limit)
                .append(" alasan unik di place_reasons untuk SEMUA id berikut):\n");
        if (topPlaces != null) {
            for (int i = 0; i < limit; i++) {
                ScoredPlace sp = topPlaces.get(i);
                Place p = sp != null ? sp.place : null;
                if (p == null) continue;
                String distStr = sp.distanceMeters < 1000f
                        ? Math.round(sp.distanceMeters) + " m"
                        : String.format(Locale.ROOT, "%.1f km", sp.distanceMeters / 1000f);
                String env = p.hasAc ? "indoor ber-AC" : (p.isIndoor ? "indoor" : "outdoor santai");
                String price = p.priceTier <= 1 ? "hemat" : (p.priceTier == 2 ? "menengah" : "premium");
                sb.append(String.format(
                        Locale.ROOT,
                        "- id=%d | %s | kategori=%s | jarak=%s | harga=%s | ruang=%s | tipe=%s | skor=%d%%\n",
                        p.id,
                        p.name,
                        p.category,
                        distStr,
                        price,
                        env,
                        p.foodTemp,
                        Math.round(sp.totalScore)
                ));
            }
        }
        return sb.toString();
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
