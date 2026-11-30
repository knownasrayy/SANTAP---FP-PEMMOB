package com.santap.app.ai.model;

import com.santap.app.data.model.Place;

/**
 * Output hasil penilaian satu tempat makan untuk ditampilkan pada Fitur 1 (Daftar Rekomendasi)
 * dan Fitur 2 (Pin Warna pada Peta OSMDroid).
 */
public class ScoredPlace implements Comparable<ScoredPlace> {

    public enum PinColor {
        /** Skor >= 75: Sangat Cocok */
        GREEN,
        /** Skor 50..74.99: Cukup Cocok */
        YELLOW,
        /** Skor < 50: Alternatif */
        GRAY
    }

    public final Place place;
    public final float totalScore;
    public final float moodScore;
    public final float weatherScore;
    public final float dayNightScore;
    public final float distanceScore;
    public final float distanceMeters;
    public final PinColor pinColor;
    public final String aiReason;
    public final String analysisSource;

    public ScoredPlace(
            Place place,
            float totalScore,
            float moodScore,
            float weatherScore,
            float dayNightScore,
            float distanceScore,
            float distanceMeters,
            String aiReason,
            String analysisSource
    ) {
        this.place = place;
        this.totalScore = clampScore(totalScore);
        this.moodScore = clampScore(moodScore);
        this.weatherScore = clampScore(weatherScore);
        this.dayNightScore = clampScore(dayNightScore);
        this.distanceScore = clampScore(distanceScore);
        this.distanceMeters = Math.max(0.0f, distanceMeters);
        this.pinColor = resolvePinColor(this.totalScore);
        this.aiReason = aiReason != null ? aiReason : "";
        this.analysisSource = analysisSource != null ? analysisSource : ParsedMoodIntent.SOURCE_OFFLINE_FALLBACK;
    }

    public static PinColor resolvePinColor(float score) {
        if (score >= 75.0f) {
            return PinColor.GREEN;
        } else if (score >= 50.0f) {
            return PinColor.YELLOW;
        } else {
            return PinColor.GRAY;
        }
    }

    private static float clampScore(float value) {
        if (Float.isNaN(value) || value < 0.0f) {
            return 0.0f;
        }
        if (value > 100.0f) {
            return 100.0f;
        }
        return Math.round(value * 10.0f) / 10.0f;
    }

    @Override
    public int compareTo(ScoredPlace other) {
        int scoreCompare = Float.compare(other.totalScore, this.totalScore);
        if (scoreCompare != 0) {
            return scoreCompare;
        }
        return Float.compare(this.distanceMeters, other.distanceMeters);
    }
}
