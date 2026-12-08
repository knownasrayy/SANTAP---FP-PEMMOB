package com.santap.app.ai;

import com.santap.app.ai.model.MoodAnalysisInput;
import com.santap.app.ai.model.ParsedMoodIntent;
import com.santap.app.ai.model.ScoredPlace;
import com.santap.app.data.model.Place;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

/**
 * Mesin penilaian deterministik SANTAP sesuai SANTAP_SSOT v1.4 Bagian 10.2.4:
 * S_total = 0.40 * S_mood + 0.25 * S_cuaca + 0.15 * S_siang_malam + 0.20 * S_jarak
 */
public class ContextFusionScorer {

    public static final float WEIGHT_MOOD = 0.40f;
    public static final float WEIGHT_WEATHER = 0.25f;
    public static final float WEIGHT_DAY_NIGHT = 0.15f;
    public static final float WEIGHT_DISTANCE = 0.20f;

    private static final double EARTH_RADIUS_METERS = 6371000.0;
    private static final int DEFAULT_SHAKE_TOP_N = 6;

    private final ReasonBuilder reasonBuilder;

    public ContextFusionScorer() {
        this(new ReasonBuilder());
    }

    public ContextFusionScorer(ReasonBuilder reasonBuilder) {
        this.reasonBuilder = reasonBuilder != null ? reasonBuilder : new ReasonBuilder();
    }

    /**
     * Menghitung skor kecocokan seluruh daftar tempat makan dan mengurutkannya dari skor tertinggi.
     */
    public List<ScoredPlace> scoreAll(
            List<Place> places,
            MoodAnalysisInput input,
            ParsedMoodIntent intent
    ) {
        List<ScoredPlace> results = new ArrayList<>();
        if (places == null || places.isEmpty()) {
            return results;
        }

        MoodAnalysisInput safeInput = input != null ? input : new MoodAnalysisInput();
        ParsedMoodIntent safeIntent = intent != null ? intent : new ParsedMoodIntent();
        float maxRadius = safeInput.maxRadiusMeters > 0
                ? safeInput.maxRadiusMeters
                : MoodAnalysisInput.DEFAULT_MAX_RADIUS_METERS;

        for (Place place : places) {
            if (place == null) {
                continue;
            }
            float distanceMeters = (float) calculateHaversineMeters(
                    safeInput.userLat,
                    safeInput.userLon,
                    place.latitude,
                    place.longitude
            );

            float moodScore = scoreMood(place, safeInput, safeIntent);
            float weatherScore = scoreWeather(place, safeInput);
            float dayNightScore = scoreDayNight(place, safeInput);
            float distanceScore = scoreDistance(distanceMeters, maxRadius);

            float totalScore = WEIGHT_MOOD * moodScore
                    + WEIGHT_WEATHER * weatherScore
                    + WEIGHT_DAY_NIGHT * dayNightScore
                    + WEIGHT_DISTANCE * distanceScore;

            String reason = reasonBuilder.build(place, safeInput, safeIntent, distanceMeters);

            results.add(new ScoredPlace(
                    place,
                    totalScore,
                    moodScore,
                    weatherScore,
                    dayNightScore,
                    distanceScore,
                    distanceMeters,
                    reason,
                    safeIntent.analysisSource
            ));
        }

        Collections.sort(results);
        return results;
    }

    /**
     * Menyaring hasil berdasarkan filter radius jarak dan batas price_tier (Fitur 2).
     */
    public List<ScoredPlace> applyFilter(
            List<ScoredPlace> scoredPlaces,
            float maxRadiusMeters,
            int maxPriceTier
    ) {
        List<ScoredPlace> filtered = new ArrayList<>();
        if (scoredPlaces == null) {
            return filtered;
        }
        for (ScoredPlace item : scoredPlaces) {
            boolean withinRadius = maxRadiusMeters <= 0 || item.distanceMeters <= maxRadiusMeters;
            boolean withinPrice = maxPriceTier <= 0 || item.place.priceTier <= maxPriceTier;
            if (withinRadius && withinPrice) {
                filtered.add(item);
            }
        }
        return filtered;
    }

    /**
     * Aksi Kocok HP (Shake-to-SANTAP): melakukan acak ulang cerdas (Weighted Shuffle)
     * hanya pada kandidat Top-N skor tertinggi agar hasil acak tetap relevan dengan mood & cuaca,
     * sambil menghindari pengulangan peringkat #1 sebelumnya jika kandidat > 1.
     */
    public List<ScoredPlace> weightedShuffleTopN(List<ScoredPlace> sortedPlaces, int topN, Random random) {
        if (sortedPlaces == null || sortedPlaces.size() <= 1) {
            return sortedPlaces != null ? new ArrayList<>(sortedPlaces) : new ArrayList<>();
        }
        Random rng = random != null ? random : new Random();
        int limit = Math.min(Math.max(2, topN <= 0 ? DEFAULT_SHAKE_TOP_N : topN), sortedPlaces.size());

        List<ScoredPlace> pool = new ArrayList<>(sortedPlaces.subList(0, limit));
        List<ScoredPlace> remaining = new ArrayList<>(sortedPlaces.subList(limit, sortedPlaces.size()));

        int previousTopId = sortedPlaces.get(0).place.id;
        List<ScoredPlace> shuffledTop = new ArrayList<>(limit);

        while (!pool.isEmpty()) {
            ScoredPlace picked = pickWeighted(pool, rng, shuffledTop.isEmpty() ? previousTopId : -1);
            shuffledTop.add(picked);
            pool.remove(picked);
        }

        shuffledTop.addAll(remaining);
        return shuffledTop;
    }

    private ScoredPlace pickWeighted(List<ScoredPlace> pool, Random rng, int avoidPlaceId) {
        if (pool.size() == 1) {
            return pool.get(0);
        }
        double totalWeight = 0.0;
        double[] weights = new double[pool.size()];
        for (int i = 0; i < pool.size(); i++) {
            ScoredPlace candidate = pool.get(i);
            double w = Math.max(1.0, candidate.totalScore);
            if (candidate.place.id == avoidPlaceId) {
                w *= 0.10; // Turunkan peluang agar hasil shake terasa segar
            }
            weights[i] = w;
            totalWeight += w;
        }
        double roll = rng.nextDouble() * totalWeight;
        double cumulative = 0.0;
        for (int i = 0; i < pool.size(); i++) {
            cumulative += weights[i];
            if (roll <= cumulative) {
                return pool.get(i);
            }
        }
        return pool.get(pool.size() - 1);
    }

    /**
     * S_mood (0..100, bobot 40%):
     * Kecocokan mood, preferensi hidangan, harga, suasana, dan tag suasana pengguna (Fitur 4).
     */
    float scoreMood(Place place, MoodAnalysisInput input, ParsedMoodIntent intent) {
        float score = 20.0f;
        Set<String> placeTags = parseTagSet(place.moodTags);
        placeTags.addAll(parseTagSet(place.userVibeTags));
        if (place.getVibeTags() != null) {
            for (String vibe : place.getVibeTags()) {
                if (vibe != null && !vibe.trim().isEmpty()) {
                    for (String part : vibe.toLowerCase(Locale.ROOT).split("[,/\\s]+")) {
                        String trimmed = part.trim();
                        if (!trimmed.isEmpty()) {
                            placeTags.add(trimmed);
                            if ("kantong".equals(trimmed) || "ramah".equals(trimmed)) {
                                placeTags.add("hemat");
                            } else if ("tenang".equals(trimmed) || "cozy".equals(trimmed) || "wifi".equals(trimmed)) {
                                placeTags.add("nugas");
                                placeTags.add("stres");
                            }
                        }
                    }
                }
            }
        }

        // 1. Kecocokan emosi utama (maks +40)
        if (intent.detectedEmotion != null && placeTags.contains(intent.detectedEmotion.toLowerCase(Locale.ROOT))) {
            score += 40.0f;
        } else if ("santai".equals(intent.detectedEmotion) && ("kafe".equals(place.category) || "kedai_minum".equals(place.category))) {
            score += 25.0f;
        }

        // 2. Kecocokan suhu/jenis hidangan (maks +20)
        if (intent.preferredFoodTemp != null && !"neutral".equals(intent.preferredFoodTemp)) {
            if (intent.preferredFoodTemp.equals(place.foodTemp)) {
                score += 20.0f;
            } else if ("hot_soup".equals(intent.preferredFoodTemp) && "warm".equals(place.foodTemp)) {
                score += 10.0f;
            } else if ("warm".equals(intent.preferredFoodTemp) && "hot_soup".equals(place.foodTemp)) {
                score += 12.0f;
            }
        } else {
            score += 10.0f;
        }

        // 3. Kecocokan budget / price_tier (maks +15 / penalti tegas saat melebihi batas hemat)
        if (place.priceTier <= intent.maxPriceTier) {
            score += (intent.maxPriceTier == 1 && place.priceTier == 1) ? 15.0f : 10.0f;
        } else {
            float penaltyPerTier = (intent.maxPriceTier == 1) ? 32.0f : 18.0f;
            score -= (place.priceTier - intent.maxPriceTier) * penaltyPerTier;
        }

        // 4. Kecocokan suasana & kata kunci tambahan (maks +15)
        if ("indoor_ac".equals(intent.preferredAtmosphere) && place.hasAc) {
            score += 8.0f;
        } else if ("indoor_cozy".equals(intent.preferredAtmosphere) && place.isIndoor) {
            score += 6.0f;
            if ("dim_cozy".equals(place.lightPref)) {
                score += 4.0f;
            }
        }

        if (intent.extraKeywords != null) {
            int keywordBonus = 0;
            String lowerCat = place.category != null ? place.category.toLowerCase(Locale.ROOT) : "";
            String lowerName = place.name != null ? place.name.toLowerCase(Locale.ROOT) : "";
            boolean wantsCafe = false;
            boolean wantsNugas = false;
            boolean wantsHotSoup = false;
            boolean wantsWarm = false;
            boolean wantsColdFresh = false;
            boolean wantsSweet = false;
            boolean wantsSpicy = false;
            boolean wantsAc = false;
            for (String kw : intent.extraKeywords) {
                if ("kafe".equals(kw) || "kopi".equals(kw)) {
                    wantsCafe = true;
                }
                if ("nugas".equals(kw)) {
                    wantsNugas = true;
                }
                if ("ac".equals(kw)) {
                    wantsAc = true;
                }
                if ("kuah".equals(kw)) {
                    wantsHotSoup = true;
                }
                if ("hangat".equals(kw)) {
                    wantsWarm = true;
                }
                if ("segar".equals(kw)) {
                    wantsColdFresh = true;
                }
                if ("manis".equals(kw)) {
                    wantsSweet = true;
                }
                if ("pedas".equals(kw)) {
                    wantsSpicy = true;
                }
                if (placeTags.contains(kw) || lowerCat.contains(kw) || lowerName.contains(kw)) {
                    keywordBonus += 5;
                }
            }
            score += Math.min(10.0f, keywordBonus);
            // Bonus & penalti eksplisit kategori kafe/ruang nugas saat pengguna meminta cafe/wifi/tubes (BUG-SANTAP-020)
            boolean isCafeLike = lowerCat.contains("kafe") || lowerName.contains("cafe") || lowerName.contains("kopi");
            if (wantsCafe) {
                score += isCafeLike ? 14.0f : -22.0f;
            }
            if (wantsNugas) {
                boolean isStudyFriendly = placeTags.contains("nugas") || (place.hasAc && isCafeLike);
                score += isStudyFriendly ? 10.0f : -10.0f;
            }
            if (wantsAc && !place.hasAc) {
                score -= 18.0f;
            }
            // Hormati permintaan suhu/rasa eksplisit di prompt bahkan saat cuaca luar berlawanan (misal panas 34C tapi minta kuah hangat)
            if (wantsHotSoup) {
                if ("hot_soup".equals(place.foodTemp)) {
                    score += 14.0f;
                } else if ("cold_fresh".equals(place.foodTemp)) {
                    score -= 28.0f;
                } else {
                    score -= 10.0f;
                }
            } else if (wantsWarm) {
                if ("warm".equals(place.foodTemp) || "hot_soup".equals(place.foodTemp)) {
                    score += 12.0f;
                } else if ("cold_fresh".equals(place.foodTemp)) {
                    score -= 24.0f;
                }
            }
            if (wantsColdFresh || wantsSweet) {
                boolean isDessertOrCold = "cold_fresh".equals(place.foodTemp)
                        || lowerName.contains("mixue") || lowerName.contains("gelato")
                        || lowerName.contains("ice") || lowerName.contains("zangrandi")
                        || lowerName.contains("es ");
                score += isDessertOrCold ? 14.0f : -18.0f;
            }
            if (wantsSpicy) {
                boolean isSpicyPlace = lowerName.contains("penyet") || lowerName.contains("sambel")
                        || lowerName.contains("sambal") || lowerName.contains("geprek")
                        || lowerName.contains("gacoan") || lowerName.contains("rawon")
                        || lowerName.contains("bebek") || lowerName.contains("padang");
                score += isSpicyPlace ? 14.0f : -16.0f;
            }
        }

        // 5. Rating sebagai tie-breaker halus (maks +5)
        score += Math.max(0.0f, Math.min(5.0f, (place.baseRating - 4.0f) * 5.0f));

        return clamp(score);
    }

    /**
     * S_cuaca (0..100, bobot 25%):
     * Kecocokan kondisi Open-Meteo (hujan / sejuk / panas) dengan is_indoor, has_ac, food_temp, & weather_tags.
     */
    float scoreWeather(Place place, MoodAnalysisInput input) {
        float score = 40.0f;
        Set<String> weatherTags = parseTagSet(place.weatherTags);

        if (input.isRaining || input.weatherTempC < 25.0f) {
            if (place.isIndoor) {
                score += 25.0f;
            } else if (input.isRaining) {
                score -= 25.0f; // Outdoor saat hujan kurang nyaman
            }
            if ("hot_soup".equals(place.foodTemp)) {
                score += 25.0f;
            } else if ("warm".equals(place.foodTemp)) {
                score += 15.0f;
            } else if ("cold_fresh".equals(place.foodTemp)) {
                score -= 10.0f;
            }
            if (weatherTags.contains("rain") || weatherTags.contains("cool")) {
                score += 10.0f;
            }
        } else if (input.weatherTempC > 31.0f) {
            if (place.hasAc) {
                score += 25.0f;
            } else if (place.isIndoor) {
                score += 10.0f;
            }
            if ("cold_fresh".equals(place.foodTemp)) {
                score += 25.0f;
            } else if ("neutral".equals(place.foodTemp)) {
                score += 10.0f;
            } else if ("hot_soup".equals(place.foodTemp) && !place.hasAc) {
                score -= 10.0f;
            }
            if (weatherTags.contains("hot")) {
                score += 10.0f;
            }
        } else {
            // Cuaca normal/sejuk nyaman (25..31 C tanpa hujan)
            score += 25.0f;
            if (place.isIndoor) {
                score += 15.0f;
            }
            if (weatherTags.contains("cool") || weatherTags.contains("day") || weatherTags.contains("night")) {
                score += 10.0f;
            }
        }

        return clamp(score);
    }

    /**
     * S_siang_malam (0..100, bobot 15%):
     * Kesesuaian status Siang/Malam & intensitas Lux Sensor.TYPE_LIGHT dengan weather_tags & light_pref.
     */
    float scoreDayNight(Place place, MoodAnalysisInput input) {
        float score = 45.0f;
        Set<String> weatherTags = parseTagSet(place.weatherTags);

        if (input.isDarkOrDimAtmosphere()) {
            // Malam atau suasana redup (< 50 Lux)
            if (weatherTags.contains("night")) {
                score += 25.0f;
            }
            if ("dim_cozy".equals(place.lightPref)) {
                score += 25.0f;
            } else if ("any".equals(place.lightPref)) {
                score += 15.0f;
            }
            if (place.isIndoor) {
                score += 5.0f;
            }
        } else if (input.isBrightHotOutdoor()) {
            // Siang terik (> 1000 Lux)
            if (weatherTags.contains("day")) {
                score += 15.0f;
            }
            if ("bright_ac".equals(place.lightPref)) {
                score += 20.0f;
            } else if ("any".equals(place.lightPref)) {
                score += 10.0f;
            }
            if (place.isIndoor && place.hasAc) {
                score += 20.0f;
            } else if (place.isIndoor) {
                score += 10.0f;
            }
        } else {
            // Siang normal (50..1000 Lux)
            if (weatherTags.contains("day")) {
                score += 25.0f;
            }
            if ("any".equals(place.lightPref) || "bright_ac".equals(place.lightPref)) {
                score += 20.0f;
            } else {
                score += 10.0f;
            }
        }

        return clamp(score);
    }

    /**
     * S_jarak (0..100, bobot 20%):
     * S_jarak = max(0, 100 * (1 - d_meter / R_maks))
     */
    float scoreDistance(float distanceMeters, float maxRadiusMeters) {
        if (maxRadiusMeters <= 0.0f) {
            return 0.0f;
        }
        float raw = 100.0f * (1.0f - (distanceMeters / maxRadiusMeters));
        return clamp(raw);
    }

    /**
     * Menghitung jarak garis lurus dua koordinat GPS dalam meter menggunakan rumus Haversine.
     */
    public static double calculateHaversineMeters(
            double lat1,
            double lon1,
            double lat2,
            double lon2
    ) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double radLat1 = Math.toRadians(lat1);
        double radLat2 = Math.toRadians(lat2);

        double a = Math.sin(dLat / 2.0) * Math.sin(dLat / 2.0)
                + Math.cos(radLat1) * Math.cos(radLat2)
                * Math.sin(dLon / 2.0) * Math.sin(dLon / 2.0);
        double c = 2.0 * Math.atan2(Math.sqrt(a), Math.sqrt(1.0 - a));
        return EARTH_RADIUS_METERS * c;
    }

    private Set<String> parseTagSet(String csvTags) {
        Set<String> set = new HashSet<>();
        if (csvTags == null || csvTags.trim().isEmpty()) {
            return set;
        }
        for (String token : csvTags.toLowerCase(Locale.ROOT).split(",")) {
            String trimmed = token.trim();
            if (!trimmed.isEmpty()) {
                set.add(trimmed);
            }
        }
        return set;
    }

    private float clamp(float value) {
        if (value < 0.0f) {
            return 0.0f;
        }
        if (value > 100.0f) {
            return 100.0f;
        }
        return value;
    }
}
