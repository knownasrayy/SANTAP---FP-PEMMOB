package com.santap.app.ui.common;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.santap.app.data.model.Place;

import java.util.Locale;

/**
 * Pembentuk pesan notifikasi & respon balik interaktif dari SANTAP AI ketika pengguna
 * mengetuk rekomendasi di Tab AI, membuka Detail Tempat, menekan tombol feedback AI,
 * atau memilih pin lokasi di Peta.
 */
public final class AiInteractiveFeedback {

    private AiInteractiveFeedback() {
        // Utility class
    }

    @NonNull
    public static String buildCardTapNotification(
            @Nullable Place place,
            @Nullable String activeMood,
            boolean isRaining
    ) {
        if (place == null) {
            return "✦ SANTAP AI: Membuka detail rekomendasi kuliner pilihanmu...";
        }
        String moodLower = activeMood != null ? activeMood.trim().toLowerCase(Locale.ROOT) : "lelah";
        String name = place.getName();
        int score = place.getAiScore();
        String dist = place.getFormattedDistance();

        if (moodLower.contains("stres") || moodLower.contains("galau") || moodLower.contains("nugas")) {
            return String.format(Locale.ROOT,
                    "✦ SANTAP AI: Pilihan pas untuk tenangkan pikiran! %s (%d%% cocok, %s).",
                    name, score, dist);
        }
        if (moodLower.contains("senang") || moodLower.contains("bahagia")) {
            return String.format(Locale.ROOT,
                    "✦ SANTAP AI: Seru buat rayakan mood bagusmu! %s (%d%% cocok, %s).",
                    name, score, dist);
        }
        if (moodLower.contains("hemat")) {
            return String.format(Locale.ROOT,
                    "✦ SANTAP AI: Pilihan hemat cerdas (%s)! %s (%d%% cocok).",
                    place.getPriceTierLabel(), name, score);
        }
        if (isRaining) {
            return String.format(Locale.ROOT,
                    "✦ SANTAP AI: Cocok untuk cuaca hujan! %s (%d%% cocok, %s).",
                    name, score, dist);
        }
        return String.format(Locale.ROOT,
                "✦ SANTAP AI: Pilihan mantap buat recharge energi! %s (%d%% cocok, %s).",
                name, score, dist);
    }

    @NonNull
    public static String buildDetailGreeting(
            @Nullable Place place,
            @Nullable String activeMood,
            boolean isRaining
    ) {
        if (place == null) {
            return "SANTAP AI siap membantumu cek kecocokan dan arah kompas ke lokasi ini.";
        }
        String moodLabel = (activeMood != null && !activeMood.trim().isEmpty())
                ? activeMood.trim()
                : "Lelah";
        String envHint = place.isHasAc()
                ? "ber-AC nyaman"
                : (place.isIndoor() ? "area indoor nyaman" : "suasana santai");
        String weatherNote = isRaining ? " saat cuaca hujan" : "";
        return String.format(
                Locale.ROOT,
                "Pilihan bagus untuk mood %s%s! %s punya kecocokan %d%% (%s, %s). Apakah rekomendasi ini pas buatmu?",
                moodLabel,
                weatherNote,
                place.getName(),
                place.getAiScore(),
                envHint,
                place.getFormattedDistance()
        );
    }

    @NonNull
    public static String buildPositiveFeedbackAck(@Nullable Place place) {
        String name = place != null ? place.getName() : "tempat ini";
        return "✦ SANTAP AI mencatat seleramu! " + name + " ditandai 'Cocok AI' agar rekomendasi berikutnya makin akurat.";
    }

    @NonNull
    public static String buildNextAlternativeNotice(@Nullable Place nextPlace, @Nullable String activeMood) {
        String moodLabel = (activeMood != null && !activeMood.trim().isEmpty()) ? activeMood.trim() : "Lelah";
        if (nextPlace == null) {
            return "✦ SANTAP AI: Ini sudah kandidat paling cocok di sekitar lokasimu saat ini.";
        }
        return String.format(
                Locale.ROOT,
                "✦ SANTAP AI menyiapkan alternatif lain untuk mood %s: %s (%d%% cocok)!",
                moodLabel,
                nextPlace.getName(),
                nextPlace.getAiScore()
        );
    }

    @NonNull
    public static String buildMapPinInsight(@Nullable Place place, @Nullable String activeMood) {
        if (place == null) {
            return "✦ SANTAP AI: Lokasi dipilih di peta.";
        }
        String moodLabel = (activeMood != null && !activeMood.trim().isEmpty()) ? activeMood.trim() : "Lelah";
        String env = place.isHasAc() ? "Indoor AC" : (place.isIndoor() ? "Indoor" : "Outdoor");
        return String.format(
                Locale.ROOT,
                "✦ AI (%s): %s (%d%% cocok • %s • %s)",
                moodLabel,
                place.getName(),
                place.getAiScore(),
                env,
                place.getFormattedDistance()
        );
    }
}
