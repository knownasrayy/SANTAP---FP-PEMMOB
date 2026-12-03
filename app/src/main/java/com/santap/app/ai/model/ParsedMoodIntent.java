package com.santap.app.ai.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Hasil terstruktur dari analisis mood pengguna (baik dari Gemini/Groq API maupun OfflineMoodLexicon).
 */
public class ParsedMoodIntent {
    public static final String SOURCE_LLM_API = "llm_api";
    public static final String SOURCE_LOCAL_ML = "local_ml_model";
    public static final String SOURCE_OFFLINE_FALLBACK = "offline_fallback";

    /** stres | lelah | senang | hemat | lapar | santai */
    public String detectedEmotion;
    /** hot_soup | warm | cold_fresh | neutral */
    public String preferredFoodTemp;
    /** indoor_cozy | indoor_ac | any */
    public String preferredAtmosphere;
    /** 1 = Hemat, 2 = Menengah, 3 = Bebas/Premium */
    public int maxPriceTier;
    /** llm_api | local_ml_model | offline_fallback */
    public String analysisSource;
    /** Tingkat keyakinan prediksi model (0.0 - 1.0) */
    public float confidence;
    /** Ringkasan singkat keinginan pengguna untuk memperkaya kalimat alasan AI */
    public String reasonHint;
    /** Kata kunci tambahan yang terdeteksi (misal: nugas, pedas, kopi, kuah, manis, cepat) */
    public List<String> extraKeywords;

    public ParsedMoodIntent() {
        this.detectedEmotion = "santai";
        this.preferredFoodTemp = "neutral";
        this.preferredAtmosphere = "any";
        this.maxPriceTier = 3;
        this.analysisSource = SOURCE_OFFLINE_FALLBACK;
        this.confidence = 1.0f;
        this.reasonHint = "";
        this.extraKeywords = new ArrayList<>();
    }

    public ParsedMoodIntent(
            String detectedEmotion,
            String preferredFoodTemp,
            String preferredAtmosphere,
            int maxPriceTier,
            String analysisSource,
            String reasonHint,
            List<String> extraKeywords
    ) {
        this(detectedEmotion, preferredFoodTemp, preferredAtmosphere, maxPriceTier,
                analysisSource, 1.0f, reasonHint, extraKeywords);
    }

    public ParsedMoodIntent(
            String detectedEmotion,
            String preferredFoodTemp,
            String preferredAtmosphere,
            int maxPriceTier,
            String analysisSource,
            float confidence,
            String reasonHint,
            List<String> extraKeywords
    ) {
        this.detectedEmotion = detectedEmotion != null ? detectedEmotion : "santai";
        this.preferredFoodTemp = preferredFoodTemp != null ? preferredFoodTemp : "neutral";
        this.preferredAtmosphere = preferredAtmosphere != null ? preferredAtmosphere : "any";
        this.maxPriceTier = Math.max(1, Math.min(3, maxPriceTier));
        this.analysisSource = analysisSource != null ? analysisSource : SOURCE_OFFLINE_FALLBACK;
        this.confidence = Math.max(0.0f, Math.min(1.0f, confidence));
        this.reasonHint = reasonHint != null ? reasonHint : "";
        this.extraKeywords = extraKeywords != null ? new ArrayList<>(extraKeywords) : new ArrayList<>();
    }
}
