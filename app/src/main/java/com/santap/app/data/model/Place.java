package com.santap.app.data.model;

/**
 * Model tempat makan sesuai skema tabel {@code places} di SANTAP_SSOT v1.4.
 * Siap diberi anotasi Room (@Entity, @PrimaryKey) saat integrasi database.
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

    public Place() {
        this.userVibeTags = "";
    }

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
        this.lightPref = lightPref;
        this.userVibeTags = userVibeTags != null ? userVibeTags : "";
        this.baseRating = baseRating;
    }

    public String getPriceTierLabel() {
        switch (priceTier) {
            case 1:
                return "Hemat";
            case 2:
                return "Menengah";
            case 3:
                return "Premium";
            default:
                return "Menengah";
        }
    }
}
