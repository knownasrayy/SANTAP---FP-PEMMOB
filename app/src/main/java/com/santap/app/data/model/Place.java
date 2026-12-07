package com.santap.app.data.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Model tempat makan terpadu (kompatibel dengan UI/Map Faqih & AI Engine Rayhan).
 */
public class Place {
    public int id;
    public String name;
    /** warung | kafe | resto | kedai_minum | bakmi_kuah */
    public String category;
    public double latitude;
    public double longitude;
    public String address;
    /** 1 = Hemat, 2 = Menengah, 3 = Premium */
    public int priceTier;
    public boolean isIndoor;
    public boolean hasAc;
    /** hot_soup | warm | cold_fresh | neutral */
    public String foodTemp;
    /** Dipisah koma, misal: "stres,lelah,senang,hemat,lapar,nugas,santai" */
    public String moodTags;
    /** Dipisah koma, misal: "rain,cool,hot,day,night" */
    public String weatherTags;
    /** dim_cozy | bright_ac | any */
    public String lightPref;
    /** Tag suasana tambahan dari pengguna (Fitur 4) */
    public String userVibeTags;
    public float baseRating;

    private final List<String> vibeTags;
    private int aiScore;
    private int aiMoodScore = -1;
    private int aiWeatherScore = -1;
    private int aiDistanceScore = -1;
    private String aiReason;
    private double distanceMeters;
    private boolean isFavorite;

    public Place() {
        this.lightPref = "any";
        this.userVibeTags = "";
        this.baseRating = 4.5f;
        this.vibeTags = new ArrayList<>();
        this.distanceMeters = 350.0;
        this.isFavorite = false;
    }

    /** Constructor untuk UI/Repository Faqih (origin/main). */
    public Place(int id, String name, String category, double latitude, double longitude,
                 String address, int priceTier, boolean isIndoor, boolean hasAc,
                 String foodTemp, String moodTags, String weatherTags,
                 int aiScore, String aiReason) {
        this(id, name, category, latitude, longitude, address, priceTier, isIndoor, hasAc,
                foodTemp, moodTags, weatherTags, hasAc ? "bright_ac" : "any", "", 4.5f);
        this.aiScore = aiScore;
        this.aiReason = aiReason;
    }

    /** Constructor lengkap untuk AI Engine & Seed POI Rayhan. */
    public Place(
            int id,
            String name,
            String category,
            double latitude,
            double longitude,
            String address,
            int priceTier,
            boolean isIndoor,
            boolean hasAc,
            String foodTemp,
            String moodTags,
            String weatherTags,
            String lightPref,
            String userVibeTags,
            float baseRating
    ) {
        this.id = id;
        this.name = name;
        this.category = category;
        this.latitude = latitude;
        this.longitude = longitude;
        this.address = address;
        this.priceTier = priceTier;
        this.isIndoor = isIndoor;
        this.hasAc = hasAc;
        this.foodTemp = foodTemp;
        this.moodTags = moodTags;
        this.weatherTags = weatherTags;
        this.lightPref = lightPref != null ? lightPref : "any";
        this.userVibeTags = userVibeTags != null ? userVibeTags : "";
        this.baseRating = baseRating;
        this.vibeTags = new ArrayList<>();
        if (isIndoor) this.vibeTags.add("Indoor");
        if (hasAc) this.vibeTags.add("Adem/AC");
        if (priceTier == 1) this.vibeTags.add("Ramah Kantong");
        this.distanceMeters = 350.0;
        this.isFavorite = false;
    }

    public int getId() { return id; }
    public String getName() { return name; }
    public String getCategory() { return category; }
    public double getLatitude() { return latitude; }
    public double getLongitude() { return longitude; }
    public String getAddress() { return address; }
    public int getPriceTier() { return priceTier; }
    public boolean isIndoor() { return isIndoor; }
    public boolean isHasAc() { return hasAc; }
    public String getFoodTemp() { return foodTemp; }
    public String getMoodTags() { return moodTags; }
    public String getWeatherTags() { return weatherTags; }
    public String getLightPref() { return lightPref; }
    public String getUserVibeTags() { return userVibeTags; }
    public float getBaseRating() { return baseRating; }
    public List<String> getVibeTags() { return vibeTags; }
    public int getAiScore() { return aiScore; }
    public void setAiScore(int aiScore) { this.aiScore = aiScore; }
    public int getAiMoodScore() {
        return aiMoodScore >= 0 ? aiMoodScore : Math.max(0, Math.min(100, aiScore));
    }
    public void setAiMoodScore(int aiMoodScore) { this.aiMoodScore = Math.max(0, Math.min(100, aiMoodScore)); }
    public int getAiWeatherScore() {
        return aiWeatherScore >= 0 ? aiWeatherScore : Math.max(0, Math.min(100, aiScore));
    }
    public void setAiWeatherScore(int aiWeatherScore) { this.aiWeatherScore = Math.max(0, Math.min(100, aiWeatherScore)); }
    public int getAiDistanceScore() {
        if (aiDistanceScore >= 0) {
            return aiDistanceScore;
        }
        int fallback = (int) Math.round(Math.max(15.0, Math.min(100.0, 100.0 - (distanceMeters / 35.0))));
        return fallback;
    }
    public void setAiDistanceScore(int aiDistanceScore) { this.aiDistanceScore = Math.max(0, Math.min(100, aiDistanceScore)); }
    public String getAiReason() { return aiReason; }
    public void setAiReason(String aiReason) { this.aiReason = aiReason; }
    public double getDistanceMeters() { return distanceMeters; }
    public void setDistanceMeters(double distanceMeters) { this.distanceMeters = distanceMeters; }
    public boolean isFavorite() { return isFavorite; }
    public void setFavorite(boolean favorite) { isFavorite = favorite; }

    public String getPriceTierLabel() {
        switch (priceTier) {
            case 1: return "Hemat";
            case 2: return "Menengah";
            case 3: return "Premium";
            default: return "Menengah";
        }
    }

    public String getPriceLabel() {
        switch (priceTier) {
            case 1: return "Hemat (Rp10k-25k)";
            case 2: return "Menengah (Rp25k-60k)";
            default: return "Premium (>Rp60k)";
        }
    }

    public String getFormattedDistance() {
        if (distanceMeters < 1000) {
            return Math.round(distanceMeters) + " m";
        }
        return String.format(java.util.Locale.getDefault(), "%.1f km", distanceMeters / 1000.0);
    }
}
