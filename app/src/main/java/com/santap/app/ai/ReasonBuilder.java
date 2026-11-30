package com.santap.app.ai;

import com.santap.app.ai.model.MoodAnalysisInput;
import com.santap.app.ai.model.ParsedMoodIntent;
import com.santap.app.data.model.Place;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pembentuk kalimat alasan kecocokan kuliner dalam Bahasa Indonesia yang secara eksplisit
 * menjelaskan perpaduan tiga faktor utama SSOT: Mood + Cuaca + Siang/Malam, beserta jarak.
 */
public class ReasonBuilder {

    public String build(
            Place place,
            MoodAnalysisInput input,
            ParsedMoodIntent intent,
            float distanceMeters
    ) {
        String moodPart = describeMood(intent);
        String dayNightPart = describeDayNight(input);
        String weatherPart = describeWeather(input);
        String placeHighlight = describePlaceHighlights(place, intent);
        String distancePart = formatDistance(distanceMeters);

        return String.format(
                Locale.ROOT,
                "Cocok untuk %s di %s saat %s — %s, berjarak %s dari lokasimu.",
                moodPart,
                dayNightPart,
                weatherPart,
                placeHighlight,
                distancePart
        );
    }

    private String describeMood(ParsedMoodIntent intent) {
        if (intent == null || intent.detectedEmotion == null) {
            return "suasana santai";
        }
        switch (intent.detectedEmotion) {
            case "stres":
                return "mood stres yang butuh comfort food";
            case "lelah":
                return "kondisi lelah setelah beraktivitas";
            case "senang":
                return "suasana hati senang";
            case "hemat":
                return "mode hemat ramah kantong";
            case "lapar":
                return "rasa lapar yang butuh porsi mantap";
            default:
                return "suasana santai";
        }
    }

    private String describeDayNight(MoodAnalysisInput input) {
        if (input == null) {
            return "siang hari";
        }
        if (!input.isDay) {
            return "malam hari (" + input.getLightContext() + ")";
        }
        if (input.ambientLux > 1000.0f) {
            return "siang terik";
        }
        if (input.ambientLux < 50.0f) {
            return "suasana redup";
        }
        return "siang hari";
    }

    private String describeWeather(MoodAnalysisInput input) {
        if (input == null) {
            return "cuaca cerah";
        }
        int roundedTemp = Math.round(input.weatherTempC);
        if (input.isRaining) {
            return "cuaca hujan (" + roundedTemp + "°C)";
        }
        if (input.weatherTempC < 25.0f) {
            return "udara sejuk (" + roundedTemp + "°C)";
        }
        if (input.weatherTempC > 31.0f) {
            return "cuaca panas (" + roundedTemp + "°C)";
        }
        return "cuaca nyaman (" + roundedTemp + "°C)";
    }

    private String describePlaceHighlights(Place place, ParsedMoodIntent intent) {
        List<String> highlights = new ArrayList<>();
        if (place == null) {
            return "pilihan kuliner terdekat";
        }

        if ("hot_soup".equals(place.foodTemp)) {
            highlights.add("menyajikan kuah hangat");
        } else if ("cold_fresh".equals(place.foodTemp)) {
            highlights.add("menyajikan menu segar/dingin");
        } else if ("warm".equals(place.foodTemp)) {
            highlights.add("sajian hangat mengenyangkan");
        }

        if (place.hasAc) {
            highlights.add("ruangan indoor ber-AC");
        } else if (place.isIndoor) {
            highlights.add("area indoor nyaman");
        }

        if (place.priceTier == 1) {
            highlights.add("harga hemat");
        }

        if (intent != null && intent.extraKeywords != null && intent.extraKeywords.contains("nugas")
                && place.moodTags != null && place.moodTags.contains("nugas")) {
            highlights.add("pas buat nugas");
        }

        if (highlights.isEmpty()) {
            return "pilihan kategori " + place.category + " yang relevan";
        }
        if (highlights.size() == 1) {
            return highlights.get(0);
        }
        return highlights.get(0) + " dengan " + highlights.get(1);
    }

    public static String formatDistance(float distanceMeters) {
        if (distanceMeters < 1000.0f) {
            return Math.round(distanceMeters) + " m";
        }
        return String.format(Locale.ROOT, "%.1f km", distanceMeters / 1000.0f);
    }
}
