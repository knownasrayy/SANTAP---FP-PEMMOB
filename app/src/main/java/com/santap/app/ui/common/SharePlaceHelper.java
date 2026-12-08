package com.santap.app.ui.common;

import android.content.Context;
import android.content.Intent;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.santap.app.data.model.Place;

import java.util.Locale;

/**
 * Helper fitur "Ajak Makan Bareng" untuk membagikan rekomendasi tempat makan SANTAP
 * ke WhatsApp, Telegram, atau aplikasi chat lain lengkap dengan link koordinat Google Maps.
 */
public final class SharePlaceHelper {

    private SharePlaceHelper() {
        // Utility class
    }

    @NonNull
    public static String buildShareMessage(
            @Nullable Place place,
            @Nullable String activeMood,
            boolean isRaining
    ) {
        if (place == null) {
            return "Yuk makan bareng! Lagi cari tempat kuliner seru di Surabaya pakai SANTAP.";
        }
        String mood = (activeMood != null && !activeMood.trim().isEmpty()) ? activeMood.trim() : "Santai";
        String mapsUrl = String.format(
                Locale.US,
                "https://maps.google.com/?q=%.6f,%.6f",
                place.getLatitude(),
                place.getLongitude()
        );
        String weatherNote = isRaining ? " (pas juga buat cuaca hujan)" : "";
        String reason = place.getAiReason() != null ? place.getAiReason().trim() : "";
        StringBuilder sb = new StringBuilder();
        sb.append("Yuk makan bareng di ").append(place.getName()).append("! 🍽️\n");
        sb.append("Pilihan SANTAP AI untuk mood ").append(mood).append(weatherNote)
                .append(" (").append(place.getAiScore()).append("% cocok • ")
                .append(place.getPriceTierLabel()).append(").\n");
        if (!reason.isEmpty()) {
            sb.append("Catatan AI: ").append(reason).append("\n");
        }
        sb.append("Lokasi Maps: ").append(mapsUrl);
        return sb.toString();
    }

    public static void sharePlace(
            @Nullable Context context,
            @Nullable Place place,
            @Nullable String activeMood,
            boolean isRaining
    ) {
        if (context == null || place == null) {
            return;
        }
        String message = buildShareMessage(place, activeMood, isRaining);
        Intent sendIntent = new Intent(Intent.ACTION_SEND);
        sendIntent.setType("text/plain");
        sendIntent.putExtra(Intent.EXTRA_SUBJECT, "Ajak Makan: " + place.getName());
        sendIntent.putExtra(Intent.EXTRA_TEXT, message);
        Intent chooser = Intent.createChooser(sendIntent, "Ajak teman makan lewat...");
        context.startActivity(chooser);
    }
}
