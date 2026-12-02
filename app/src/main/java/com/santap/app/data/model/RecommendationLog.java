package com.santap.app.data.model;

/**
 * Model log rekomendasi kuliner sesuai skema tabel {@code recommendation_logs} di SANTAP_SSOT v1.4.
 * Siap diberi anotasi Room (@Entity(tableName = "recommendation_logs")) saat integrasi.
 */
public class RecommendationLog {
    public long id;
    public long sessionId;
    public int placeId;
    public float totalScore;
    public float distanceMeters;
    public String aiReason;
    public boolean triggeredByShake;

    public RecommendationLog() {
    }
}
