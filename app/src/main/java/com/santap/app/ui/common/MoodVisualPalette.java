package com.santap.app.ui.common;

import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Locale;

/**
 * Mesin palet visual adaptif sesuai suasana hati (Mood-Adaptive UI & Map Styling).
 * Mengubah warna peta OSMDroid secara real-time memakai ColorMatrixColorFilter (100% gratis & offline-safe):
 * - WARM  (Lelah / Lapar / Hemat): Warm Parchment Terracotta yang hangat dan ramah mata.
 * - CALM  (Stres / Nugas / Santai): Calm Twilight Indigo-Mint untuk meredakan stres & silau mata.
 * - FRESH (Senang): Botanical Mint-Sage yang segar dan cerah.
 */
public final class MoodVisualPalette {

    public enum ThemeMode {
        WARM,
        CALM,
        FRESH
    }

    public static final class PaletteSpec {
        public final ThemeMode mode;
        public final String displayLabel;
        public final String mapTipText;
        public final String moodBannerHint;
        @ColorInt public final int accentColor;
        @ColorInt public final int accentSoftColor;
        @ColorInt public final int accentDeepColor;
        @ColorInt public final int onAccentColor;
        @ColorInt public final int routeLineColor;
        @ColorInt public final int mapChromeSurface;
        @ColorInt public final int mapChromeCard;
        @ColorInt public final int mapChromeBorder;
        @ColorInt public final int mapChromeTextPrimary;
        @ColorInt public final int mapChromeTextMuted;
        public final boolean isDarkMapChrome;

        PaletteSpec(
                ThemeMode mode,
                String displayLabel,
                String mapTipText,
                String moodBannerHint,
                @ColorInt int accentColor,
                @ColorInt int accentSoftColor,
                @ColorInt int accentDeepColor,
                @ColorInt int onAccentColor,
                @ColorInt int routeLineColor,
                @ColorInt int mapChromeSurface,
                @ColorInt int mapChromeCard,
                @ColorInt int mapChromeBorder,
                @ColorInt int mapChromeTextPrimary,
                @ColorInt int mapChromeTextMuted,
                boolean isDarkMapChrome
        ) {
            this.mode = mode;
            this.displayLabel = displayLabel;
            this.mapTipText = mapTipText;
            this.moodBannerHint = moodBannerHint;
            this.accentColor = accentColor;
            this.accentSoftColor = accentSoftColor;
            this.accentDeepColor = accentDeepColor;
            this.onAccentColor = onAccentColor;
            this.routeLineColor = routeLineColor;
            this.mapChromeSurface = mapChromeSurface;
            this.mapChromeCard = mapChromeCard;
            this.mapChromeBorder = mapChromeBorder;
            this.mapChromeTextPrimary = mapChromeTextPrimary;
            this.mapChromeTextMuted = mapChromeTextMuted;
            this.isDarkMapChrome = isDarkMapChrome;
        }
    }

    private MoodVisualPalette() {
        // Utility class
    }

    @NonNull
    public static ThemeMode resolveThemeMode(@Nullable String mood) {
        if (mood == null) {
            return ThemeMode.WARM;
        }
        String lower = mood.trim().toLowerCase(Locale.ROOT);
        if (lower.contains("stres") || lower.contains("stress") || lower.contains("nugas")
                || lower.contains("pusing") || lower.contains("teduh") || lower.contains("calm")) {
            return ThemeMode.CALM;
        }
        if (lower.contains("senang") || lower.contains("bahagia") || lower.contains("happy")
                || lower.contains("segar") || lower.contains("fresh")) {
            return ThemeMode.FRESH;
        }
        return ThemeMode.WARM;
    }

    @NonNull
    public static PaletteSpec forMood(@Nullable String mood, boolean isNightMode) {
        return forMode(resolveThemeMode(mood), isNightMode);
    }

    @NonNull
    public static PaletteSpec forMode(@NonNull ThemeMode mode, boolean isNightMode) {
        if (mode == ThemeMode.CALM) {
            return new PaletteSpec(
                    ThemeMode.CALM,
                    "Stres Teduh",
                    "Palet Twilight Indigo-Mint aktif otomatis untuk menenangkan mata.",
                    "Mood aktif: Stres (Tema UI & Peta Teduh)",
                    0xFF1A6B6A,
                    isNightMode ? 0xFF163234 : 0xFFE0F2F1,
                    0xFF124E4D,
                    0xFFFFFFFF,
                    0xFF2DD4BF,
                    0xFF151F2E,
                    0xFF1B273A,
                    0xFF2B3D54,
                    0xFFEDF5F4,
                    0xFF8CA6BF,
                    true
            );
        }
        if (mode == ThemeMode.FRESH) {
            return new PaletteSpec(
                    ThemeMode.FRESH,
                    "Senang Segar",
                    "Palet Botanical Sage-Emerald aktif untuk suasana cerah & segar.",
                    "Mood aktif: Senang (Tema Botanical Segar)",
                    0xFF15803D,
                    isNightMode ? 0xFF183324 : 0xFFE7F6EC,
                    0xFF14532D,
                    0xFFFFFFFF,
                    isNightMode ? 0xFF34D399 : 0xFF15803D,
                    isNightMode ? 0xFF16211B : 0xFFF4FBF6,
                    isNightMode ? 0xFF1E2D24 : 0xFFFFFFFF,
                    isNightMode ? 0xFF2D4536 : 0xFFCDE6D5,
                    isNightMode ? 0xFFECFDF5 : 0xFF15241B,
                    isNightMode ? 0xFF8FB89E : 0xFF4F6B5A,
                    isNightMode
            );
        }
        return new PaletteSpec(
                ThemeMode.WARM,
                "Lelah Hangat",
                "Palet Warm Parchment Terracotta aktif untuk rasa hangat & nyaman.",
                "Mood aktif: Hangat & Nyaman (Terracotta)",
                isNightMode ? 0xFFD84A0A : 0xFFC84300,
                isNightMode ? 0xFF36231B : 0xFFFDEEE4,
                0xFF9A3200,
                0xFFFFFFFF,
                isNightMode ? 0xFFF27B3B : 0xFFC84300,
                isNightMode ? 0xFF1F1C19 : 0xFFFEF9F2,
                isNightMode ? 0xFF27221E : 0xFFFFFFFF,
                isNightMode ? 0xFF3B342E : 0xFFE5D9CD,
                isNightMode ? 0xFFF7F3EE : 0xFF1C1714,
                isNightMode ? 0xFFB2A89F : 0xFF635850,
                isNightMode
        );
    }

    /**
     * Menghasilkan matriks warna 4x5 (20 float) untuk filter ubin OSMDroid sesuai mood & mode malam.
     * Metode murni Java agar mudah diuji unit test tanpa dependency GPU.
     */
    @NonNull
    public static float[] buildMapTileColorMatrixValues(@NonNull ThemeMode mode, boolean isNightMode) {
        if (mode == ThemeMode.CALM) {
            // Calm Twilight Indigo-Mint: Invert + Hue-Rotate 180 deg (hijau tetap eucalyptus, air tetap marine teal, daratan midnight indigo!)
            return new float[]{
                     0.49f, -1.23f, -0.12f, 0f, 232f,
                    -0.37f, -0.37f, -0.12f, 0f, 244f,
                    -0.37f, -1.23f,  0.74f, 0f, 254f,
                     0.00f,  0.00f,  0.00f, 1f,   0f
            };
        }
        if (mode == ThemeMode.FRESH) {
            if (isNightMode) {
                // Deep Botanical Forest Night Map
                return new float[]{
                         0.47f, -1.21f, -0.12f, 0f, 224f,
                        -0.36f, -0.34f, -0.11f, 0f, 240f,
                        -0.36f, -1.21f,  0.71f, 0f, 232f,
                         0.00f,  0.00f,  0.00f, 1f,   0f
                };
            }
            // Crisp Botanical Mint-Sage Daylight Map
            return new float[]{
                    0.90f, 0.02f, 0.00f, 0f,  6f,
                    0.02f, 0.98f, 0.00f, 0f,  6f,
                    0.00f, 0.03f, 0.94f, 0f,  8f,
                    0.00f, 0.00f, 0.00f, 1f,  0f
            };
        }
        // WARM (Lelah / Lapar / Hemat)
        if (isNightMode) {
            // Warm Espresso Dark Map (lebih hangat daripada cyan invert standar)
            return new float[]{
                     0.51f, -1.20f, -0.12f, 0f, 236f,
                    -0.36f, -0.38f, -0.12f, 0f, 228f,
                    -0.36f, -1.22f,  0.68f, 0f, 220f,
                     0.00f,  0.00f,  0.00f, 1f,   0f
            };
        }
        // Warm Editorial Parchment Terracotta (Light Mode)
        return new float[]{
                0.96f, 0.05f, 0.00f, 0f,  6f,
                0.03f, 0.92f, 0.00f, 0f,  2f,
                0.02f, 0.04f, 0.82f, 0f,  2f,
                0.00f, 0.00f, 0.00f, 1f,  0f
        };
    }

    @NonNull
    public static ColorMatrixColorFilter createMapTileColorFilter(@NonNull ThemeMode mode, boolean isNightMode) {
        ColorMatrix matrix = new ColorMatrix(buildMapTileColorMatrixValues(mode, isNightMode));
        return new ColorMatrixColorFilter(matrix);
    }

    /**
     * Warna tint lembut untuk tombol aktif / badge di peta.
     */
    @ColorInt
    public static int resolveMapRouteBadgeBg(@NonNull PaletteSpec spec) {
        return spec.isDarkMapChrome ? Color.argb(46, Color.red(spec.routeLineColor),
                Color.green(spec.routeLineColor), Color.blue(spec.routeLineColor)) : spec.accentSoftColor;
    }
}
