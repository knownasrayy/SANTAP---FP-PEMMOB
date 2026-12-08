package com.santap.app.ui.common;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.santap.app.data.model.AiHistoryItem;
import com.santap.app.data.model.Place;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Meringkas pola mood, kategori kuliner favorit, skor kecocokan rata-rata,
 * serta sesi terakhir dari riwayat pengguna untuk kartu Insight di Tab Favorit.
 */
public final class MoodInsightAnalyzer {

    public static class InsightSummary {
        public final String dominantMood;
        public final int dominantMoodCount;
        public final String topCategory;
        public final int avgMatchScore;
        public final int totalSessions;
        public final float warmRatio;
        public final float calmRatio;
        public final float freshRatio;
        public final String summaryText;
        public final String lastSessionMood;
        public final String lastSessionPrompt;
        public final String lastSessionPlace;

        public InsightSummary(
                String dominantMood,
                int dominantMoodCount,
                String topCategory,
                int avgMatchScore,
                int totalSessions,
                float warmRatio,
                float calmRatio,
                float freshRatio,
                String summaryText,
                String lastSessionMood,
                String lastSessionPrompt,
                String lastSessionPlace
        ) {
            this.dominantMood = dominantMood;
            this.dominantMoodCount = dominantMoodCount;
            this.topCategory = topCategory;
            this.avgMatchScore = avgMatchScore;
            this.totalSessions = totalSessions;
            this.warmRatio = warmRatio;
            this.calmRatio = calmRatio;
            this.freshRatio = freshRatio;
            this.summaryText = summaryText;
            this.lastSessionMood = lastSessionMood;
            this.lastSessionPrompt = lastSessionPrompt;
            this.lastSessionPlace = lastSessionPlace;
        }
    }

    private MoodInsightAnalyzer() {
        // Utility class
    }

    @NonNull
    public static InsightSummary analyze(
            @Nullable List<AiHistoryItem> history,
            @Nullable List<Place> favorites,
            @Nullable String personalTasteSummary
    ) {
        Map<String, Integer> moodCounts = new LinkedHashMap<>();
        int scoreSum = 0;
        int scoreCount = 0;
        int warmCount = 0;
        int calmCount = 0;
        int freshCount = 0;

        String lastMood = "Lelah";
        String lastPrompt = "";
        String lastPlace = "";

        if (history != null && !history.isEmpty()) {
            AiHistoryItem latest = history.get(0);
            if (latest != null) {
                lastMood = extractMoodLabel(latest.getMoodInput());
                lastPrompt = extractPromptQuote(latest.getMoodInput());
                lastPlace = latest.getTopRecommendation() != null ? latest.getTopRecommendation() : "";
            }
            for (AiHistoryItem item : history) {
                if (item == null) continue;
                String moodLabel = extractMoodLabel(item.getMoodInput());
                moodCounts.put(moodLabel, moodCounts.getOrDefault(moodLabel, 0) + 1);
                String lowerMood = moodLabel.toLowerCase(Locale.ROOT);
                if (lowerMood.contains("stres") || lowerMood.contains("nugas") || lowerMood.contains("galau")) {
                    calmCount++;
                } else if (lowerMood.contains("senang") || lowerMood.contains("santai")) {
                    freshCount++;
                } else {
                    warmCount++;
                }
                if (item.getTopScore() > 0) {
                    scoreSum += item.getTopScore();
                    scoreCount++;
                }
            }
        }

        String dominantMood = "Lelah";
        int dominantCount = 0;
        for (Map.Entry<String, Integer> entry : moodCounts.entrySet()) {
            if (entry.getValue() > dominantCount) {
                dominantCount = entry.getValue();
                dominantMood = entry.getKey();
            }
        }

        String topCategory = resolveTopCategory(favorites);
        int avgScore = scoreCount > 0 ? Math.round((float) scoreSum / scoreCount) : 90;
        int totalSessions = history != null ? history.size() : 0;

        int bucketSum = warmCount + calmCount + freshCount;
        float warmRatio = bucketSum > 0 ? (float) warmCount / bucketSum : 0.45f;
        float calmRatio = bucketSum > 0 ? (float) calmCount / bucketSum : 0.30f;
        float freshRatio = bucketSum > 0 ? (float) freshCount / bucketSum : 0.25f;

        StringBuilder summary = new StringBuilder();
        if (totalSessions > 0) {
            summary.append("Dari ").append(totalSessions).append(" sesi terakhir, kamu paling sering di mode ")
                    .append(dominantMood).append(" dan cocok ke kategori ").append(topCategory).append(". ");
        } else {
            summary.append("Mulai eksplorasi rekomendasi untuk melihat pola suasana hati dan seleramu. ");
        }
        if (personalTasteSummary != null && !personalTasteSummary.trim().isEmpty()) {
            summary.append("AI memprioritaskan selera: ").append(personalTasteSummary.trim()).append(".");
        } else {
            summary.append("Tandai tempat favorit atau 'Cocok Banget' agar AI makin mengenal seleramu.");
        }

        return new InsightSummary(
                dominantMood,
                dominantCount,
                topCategory,
                avgScore,
                totalSessions,
                warmRatio,
                calmRatio,
                freshRatio,
                summary.toString(),
                lastMood,
                lastPrompt,
                lastPlace
        );
    }

    private static String resolveTopCategory(@Nullable List<Place> favorites) {
        if (favorites == null || favorites.isEmpty()) {
            return "Bakmi Kuah";
        }
        Map<String, Integer> catCounts = new LinkedHashMap<>();
        for (Place p : favorites) {
            if (p == null || p.getCategory() == null || p.getCategory().trim().isEmpty()) continue;
            String cat = p.getCategory().trim();
            catCounts.put(cat, catCounts.getOrDefault(cat, 0) + 1);
        }
        String best = "Bakmi Kuah";
        int bestCount = 0;
        for (Map.Entry<String, Integer> entry : catCounts.entrySet()) {
            if (entry.getValue() > bestCount) {
                bestCount = entry.getValue();
                best = entry.getKey();
            }
        }
        return best;
    }

    @NonNull
    static String extractMoodLabel(@Nullable String moodInput) {
        if (moodInput == null || moodInput.trim().isEmpty()) {
            return "Lelah";
        }
        String trimmed = moodInput.trim();
        int bulletIdx = trimmed.indexOf("•");
        String head = bulletIdx > 0 ? trimmed.substring(0, bulletIdx).trim() : trimmed;
        if ("Shake".equalsIgnoreCase(head) || "Acak Menu".equalsIgnoreCase(head)) {
            return "Santai";
        }
        return head.isEmpty() ? "Lelah" : head;
    }

    @NonNull
    static String extractPromptQuote(@Nullable String moodInput) {
        if (moodInput == null) {
            return "";
        }
        int firstQuote = moodInput.indexOf('"');
        int lastQuote = moodInput.lastIndexOf('"');
        if (firstQuote >= 0 && lastQuote > firstQuote) {
            String inside = moodInput.substring(firstQuote + 1, lastQuote).trim();
            if ("Acak ulang rekomendasi AI".equalsIgnoreCase(inside)) {
                return "";
            }
            return inside;
        }
        return "";
    }
}
