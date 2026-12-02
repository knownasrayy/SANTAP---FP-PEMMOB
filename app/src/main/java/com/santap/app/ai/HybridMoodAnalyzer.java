package com.santap.app.ai;

import com.santap.app.ai.model.MoodAnalysisInput;
import com.santap.app.ai.model.ParsedMoodIntent;
import com.santap.app.data.remote.LlmApiService;
import com.santap.app.data.remote.LlmRequestResponse;

import java.io.IOException;

/**
 * Orkestrator Hybrid AI Engine sesuai ADR-002 (SANTAP_SSOT v1.4):
 * - Emoji cepat / offline -> langsung OfflineMoodLexicon (< 300 ms).
 * - Prompt teks bebas + online -> panggil LlmApiService (Gemini / Vertex AI, timeout <= 2.5 s).
 * - Jika LLM error / timeout / JSON invalid -> otomatis fallback ke OfflineMoodLexicon tanpa crash.
 */
public class HybridMoodAnalyzer {

    private final LlmApiService llmApiService;
    private final OfflineMoodLexicon offlineLexicon;

    public HybridMoodAnalyzer(LlmApiService llmApiService) {
        this(llmApiService, new OfflineMoodLexicon());
    }

    public HybridMoodAnalyzer(LlmApiService llmApiService, OfflineMoodLexicon offlineLexicon) {
        this.llmApiService = llmApiService;
        this.offlineLexicon = offlineLexicon != null ? offlineLexicon : new OfflineMoodLexicon();
    }

    /**
     * Menganalisis mood pengguna secara sinkron (panggil dari background thread / ExecutorService).
     */
    public ParsedMoodIntent analyze(MoodAnalysisInput input, boolean isOnline) {
        if (input == null) {
            return new ParsedMoodIntent();
        }

        // Jalur cepat: emoji tanpa teks bebas, atau tidak ada internet / API key kosong
        if (!input.hasFreeText() || !isOnline || llmApiService == null || !llmApiService.isConfigured()) {
            return offlineLexicon.analyze(input);
        }

        // Jalur online: panggil LLM API lalu gabungkan keywords offline untuk pengayaan skor
        try {
            LlmRequestResponse.MoodLlmResult llmResult = llmApiService.analyzeFreeText(input);
            ParsedMoodIntent offlineRef = offlineLexicon.analyze(input);

            int maxPrice = llmResult.maxPrice;
            if (input.filterMaxPriceTier >= 1 && input.filterMaxPriceTier <= 3) {
                maxPrice = Math.min(maxPrice, input.filterMaxPriceTier);
            }

            return new ParsedMoodIntent(
                    llmResult.emotion,
                    llmResult.foodTemp,
                    llmResult.atmosphere,
                    maxPrice,
                    ParsedMoodIntent.SOURCE_LLM_API,
                    llmResult.reasonHint,
                    offlineRef.extraKeywords
            );
        } catch (IOException | RuntimeException fallbackTrigger) {
            // Fallback aman tanpa crash (ADR-002)
            return offlineLexicon.analyze(input);
        }
    }
}
