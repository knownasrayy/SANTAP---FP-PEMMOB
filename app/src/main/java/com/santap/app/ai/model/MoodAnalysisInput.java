package com.santap.app.ai.model;

/**
 * Payload input konteks lengkap untuk analisis mood dan rekomendasi kuliner SANTAP.
 * Menggabungkan input pengguna (Fitur 1 & 5) dengan data sensor/cuaca real-time (Fitur 3).
 */
public class MoodAnalysisInput {
    public static final float DEFAULT_MAX_RADIUS_METERS = 3000.0f;

    /** Teks curhat / keinginan makanan bebas dari pengguna (boleh kosong jika pakai emoji). */
    public String rawText;
    /** Emoji mood cepat: "stres" | "lelah" | "senang" | "hemat" | "lapar" (boleh null/kosong). */
    public String selectedEmoji;
    /** Preferensi makanan awal akun saat Register (dari tabel users.initial_food_pref). */
    public String initialFoodPref;

    /** Lokasi pengguna dari Sensor 1 (GPS). Default Surabaya: -7.2575, 112.7521. */
    public double userLat;
    public double userLon;

    /** Data cuaca real-time dari Open-Meteo API. */
    public float weatherTempC;
    public int weatherCode;
    public boolean isRaining;

    /** Data Sensor 3: Ambient Light (Lux) + status Siang/Malam. */
    public float ambientLux;
    public boolean isDay;

    /** Filter tambahan opsional dari UI (Fitur 2). */
    public float maxRadiusMeters = DEFAULT_MAX_RADIUS_METERS;
    /** 0 = tanpa batas harga tambahan, 1..3 = batas maksimum price_tier. */
    public int filterMaxPriceTier = 0;

    public MoodAnalysisInput() {
        this.userLat = -7.2575;
        this.userLon = 112.7521;
        this.weatherTempC = 29.0f;
        this.isDay = true;
        this.ambientLux = 250.0f;
    }

    public boolean hasFreeText() {
        return rawText != null && !rawText.trim().isEmpty();
    }

    public boolean hasSelectedEmoji() {
        return selectedEmoji != null && !selectedEmoji.trim().isEmpty();
    }

    /** "siang" | "malam" sesuai kolom mood_sessions.day_night_context */
    public String getDayNightContext() {
        return isDay ? "siang" : "malam";
    }

    /** "gelap" | "redup" | "terang" | "terik" sesuai kolom mood_sessions.light_context */
    public String getLightContext() {
        if (ambientLux < 10.0f) {
            return "gelap";
        } else if (ambientLux < 50.0f) {
            return "redup";
        } else if (ambientLux <= 1000.0f) {
            return "terang";
        } else {
            return "terik";
        }
    }

    public boolean isDarkOrDimAtmosphere() {
        return !isDay || ambientLux < 50.0f;
    }

    public boolean isBrightHotOutdoor() {
        return isDay && ambientLux > 1000.0f;
    }
}
