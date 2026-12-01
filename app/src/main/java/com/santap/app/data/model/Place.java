package com.santap.app.data.model;

import java.util.ArrayList;
import java.util.List;

public class Place {
    private final int id;
    private final String name;
    private final String category;
    private final double latitude;
    private final double longitude;
    private final String address;
    private final int priceTier; // 1 = Hemat, 2 = Menengah, 3 = Premium
    private final boolean isIndoor;
    private final boolean hasAc;
    private final String foodTemp; // hot_soup, warm, cold_fresh, neutral
    private final String moodTags;
    private final String weatherTags;
    private final List<String> vibeTags;
    private int aiScore;
    private String aiReason;
    private double distanceMeters;
    private boolean isFavorite;

    public Place(int id, String name, String category, double latitude, double longitude,
                 String address, int priceTier, boolean isIndoor, boolean hasAc,
                 String foodTemp, String moodTags, String weatherTags,
                 int aiScore, String aiReason) {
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
        this.vibeTags = new ArrayList<>();
        if (isIndoor) this.vibeTags.add("Indoor");
        if (hasAc) this.vibeTags.add("Adem/AC");
        if (priceTier == 1) this.vibeTags.add("Ramah Kantong");
        this.aiScore = aiScore;
        this.aiReason = aiReason;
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
    public List<String> getVibeTags() { return vibeTags; }
    public int getAiScore() { return aiScore; }
    public void setAiScore(int aiScore) { this.aiScore = aiScore; }
    public String getAiReason() { return aiReason; }
    public void setAiReason(String aiReason) { this.aiReason = aiReason; }
    public double getDistanceMeters() { return distanceMeters; }
    public void setDistanceMeters(double distanceMeters) { this.distanceMeters = distanceMeters; }
    public boolean isFavorite() { return isFavorite; }
    public void setFavorite(boolean favorite) { isFavorite = favorite; }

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
