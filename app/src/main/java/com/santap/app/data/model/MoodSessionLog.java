package com.santap.app.data.model;

/**
 * Model log sesi analisis mood sesuai skema tabel {@code mood_sessions} di SANTAP_SSOT v1.4.
 * Siap diberi anotasi Room (@Entity(tableName = "mood_sessions")) saat integrasi.
 */
public class MoodSessionLog {
    public long id;
    public int userId;
    public long timestampMs;
    public String rawMoodInput;
    /** stres | lelah | senang | hemat | lapar | santai */
    public String detectedEmotion;
    public double userLat;
    public double userLon;
    public float weatherTempC;
    public int weatherCode;
    public boolean isRaining;
    public float ambientLux;
    /** siang | malam */
    public String dayNightContext;
    /** gelap | redup | terang | terik */
    public String lightContext;
    /** llm_api | offline_fallback */
    public String analysisSource;

    public MoodSessionLog() {
    }
}
