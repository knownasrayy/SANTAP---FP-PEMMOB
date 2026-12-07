package com.santap.app.ai;

import com.santap.app.ai.model.MoodAnalysisInput;
import com.santap.app.ai.model.ParsedMoodIntent;
import com.santap.app.data.remote.LlmApiService;
import com.santap.app.data.remote.LlmRequestResponse;

import java.io.IOException;

/**
 * Orkestrator 3-Tier Confidence-Based Hybrid AI Engine (SANTAP_SSOT v1.4 + Model ML Kaggle):
 * - Tier 0 (Emoji cepat tanpa teks bebas): OfflineMoodLexicon (< 3 ms, 0 kuota API).
 * - Tier 1 (Teks bebas -> On-Device Kaggle-Trained Model): LocalTrainedMoodModel (< 5 ms, 0 kuota API).
 *   Jika confidence >= threshold (default 0.65), langsung pakai hasil ML lokal -> hemat kuota Gemini API!
 * - Tier 2 (Eskalasi Gemini API): Hanya dipanggil bila kalimat kompleks/ambigu (confidence < threshold)
 *   saat online, atau saat mode GEMINI_PRIORITY aktif.
 * - Tier 3 (Fallback Aman): Jika Gemini error/timeout/offline, otomatis kembali ke ML Lokal / OfflineMoodLexicon.
 */
public class HybridMoodAnalyzer {

    public enum RoutingMode {
        /** Hemat API: pakai Model ML Kaggle lokal jika yakin (>= threshold), panggil Gemini hanya bila ragu. */
        AUTO_SMART,
        /** 100% Lokal (0 kuota API): selalu pakai Model ML Kaggle + Lexicon Fallback. */
        LOCAL_ML_ONLY,
        /** Prioritas Cloud: coba Gemini API dulu saat online, fallback ke ML Kaggle / Lexicon jika gagal. */
        GEMINI_PRIORITY
    }

    private final LlmApiService llmApiService;
    private final OfflineMoodLexicon offlineLexicon;
    private volatile LocalTrainedMoodModel localTrainedModel;
    private volatile RoutingMode routingMode = RoutingMode.AUTO_SMART;

    public HybridMoodAnalyzer(LlmApiService llmApiService) {
        this(llmApiService, new OfflineMoodLexicon(), null);
    }

    public HybridMoodAnalyzer(LlmApiService llmApiService, OfflineMoodLexicon offlineLexicon) {
        this(llmApiService, offlineLexicon, null);
    }

    public HybridMoodAnalyzer(
            LlmApiService llmApiService,
            OfflineMoodLexicon offlineLexicon,
            LocalTrainedMoodModel localTrainedModel
    ) {
        this.llmApiService = llmApiService;
        this.offlineLexicon = offlineLexicon != null ? offlineLexicon : new OfflineMoodLexicon();
        this.localTrainedModel = localTrainedModel;
    }

    public void setLocalTrainedModel(LocalTrainedMoodModel model) {
        this.localTrainedModel = model;
    }

    public LocalTrainedMoodModel getLocalTrainedModel() {
        return localTrainedModel;
    }

    public void setRoutingMode(RoutingMode mode) {
        if (mode != null) {
            this.routingMode = mode;
        }
    }

    public RoutingMode getRoutingMode() {
        return routingMode;
    }

    /**
     * Menganalisis mood pengguna secara sinkron (panggil dari background thread / ExecutorService).
     */
    public ParsedMoodIntent analyze(MoodAnalysisInput input, boolean isOnline) {
        if (input == null) {
            return new ParsedMoodIntent();
        }

        // Tier 0: Emoji cepat tanpa teks bebas -> langsung OfflineMoodLexicon (< 3 ms, 0 API)
        if (!input.hasFreeText()) {
            return offlineLexicon.analyze(input);
        }

        ParsedMoodIntent offlineRef = offlineLexicon.analyze(input);
        LocalTrainedMoodModel mlModel = this.localTrainedModel;
        LocalTrainedMoodModel.Prediction mlPred = null;
        if (mlModel != null) {
            mlPred = mlModel.predict(input.rawText);
        }

        boolean canCallGemini = isOnline
                && routingMode != RoutingMode.LOCAL_ML_ONLY
                && llmApiService != null
                && llmApiService.isConfigured();

        // Tier 1 (AUTO_SMART / LOCAL_ML_ONLY): pakai Kaggle-trained ML model jika yakin atau offline!
        if (mlPred != null && mlPred.matchedVocabTerms > 0) {
            boolean confidentEnough = mlPred.emotionConfidence >= mlModel.getConfidenceThreshold();
            if (routingMode == RoutingMode.LOCAL_ML_ONLY
                    || (routingMode == RoutingMode.AUTO_SMART && confidentEnough)
                    || !canCallGemini) {
                return reconcileExplicitTextHints(
                        mlModel.toParsedMoodIntent(mlPred, input, offlineRef.extraKeywords),
                        offlineRef
                );
            }
        }

        // Tier 2: Escalation ke Gemini API (kalimat kompleks/ambigu atau mode GEMINI_PRIORITY)
        if (canCallGemini) {
            try {
                LlmRequestResponse.MoodLlmResult llmResult = llmApiService.analyzeFreeText(input);
                int maxPrice = llmResult.maxPrice;
                if (input.filterMaxPriceTier >= 1 && input.filterMaxPriceTier <= 3) {
                    maxPrice = Math.min(maxPrice, input.filterMaxPriceTier);
                }
                return reconcileExplicitTextHints(
                        new ParsedMoodIntent(
                                llmResult.emotion,
                                llmResult.foodTemp,
                                llmResult.atmosphere,
                                maxPrice,
                                ParsedMoodIntent.SOURCE_LLM_API,
                                1.0f,
                                llmResult.reasonHint,
                                offlineRef.extraKeywords
                        ),
                        offlineRef
                );
            } catch (IOException | RuntimeException ignoredFallback) {
                // Lanjut ke Tier 3 Fallback di bawah tanpa crash
            }
        }

        // Tier 3: Fallback aman: utamakan model ML lokal jika ada kata yang dikenali, selain itu OfflineMoodLexicon
        if (mlPred != null && mlPred.matchedVocabTerms > 0) {
            return reconcileExplicitTextHints(
                    mlModel.toParsedMoodIntent(mlPred, input, offlineRef.extraKeywords),
                    offlineRef
            );
        }
        return offlineRef;
    }

    /**
     * Memastikan permintaan suhu/budget eksplisit dari teks bebas (misal "manis dingin", "kuah hangat",
     * "murah/akhir bulan") tidak tertimpa oleh bias kelas umum model ML atau LLM.
     */
    private ParsedMoodIntent reconcileExplicitTextHints(ParsedMoodIntent primary, ParsedMoodIntent offlineRef) {
        if (primary == null || offlineRef == null || offlineRef.extraKeywords == null) {
            return primary;
        }
        String foodTemp = primary.preferredFoodTemp;
        int maxPrice = primary.maxPriceTier;

        if (offlineRef.extraKeywords.contains("segar") && "cold_fresh".equals(offlineRef.preferredFoodTemp)) {
            foodTemp = "cold_fresh";
        } else if (offlineRef.extraKeywords.contains("kuah") && "hot_soup".equals(offlineRef.preferredFoodTemp)) {
            foodTemp = "hot_soup";
        } else if (offlineRef.extraKeywords.contains("hangat") && "neutral".equals(foodTemp)) {
            foodTemp = "warm";
        }

        if (offlineRef.extraKeywords.contains("hemat")) {
            maxPrice = Math.min(maxPrice, 1);
        }

        if (foodTemp.equals(primary.preferredFoodTemp) && maxPrice == primary.maxPriceTier) {
            return primary;
        }
        return new ParsedMoodIntent(
                primary.detectedEmotion,
                foodTemp,
                primary.preferredAtmosphere,
                maxPrice,
                primary.analysisSource,
                primary.confidence,
                primary.reasonHint,
                primary.extraKeywords
        );
    }
}
